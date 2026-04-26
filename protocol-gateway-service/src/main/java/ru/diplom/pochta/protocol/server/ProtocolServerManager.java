package ru.diplom.pochta.protocol.server;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;
import ru.diplom.pochta.protocol.config.ProtocolGatewayProperties;
import ru.diplom.pochta.protocol.service.MailApiClient;
import ru.diplom.pochta.protocol.service.MailApiClient.AuthSession;
import ru.diplom.pochta.protocol.service.MailApiClient.MailFolder;
import ru.diplom.pochta.protocol.service.MailApiClient.MailItem;

@Component
public class ProtocolServerManager implements InitializingBean, DisposableBean {
    private static final Logger log = LoggerFactory.getLogger(ProtocolServerManager.class);
    private static final DateTimeFormatter RFC_2822 = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter IMAP_INTERNAL_DATE = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm:ss Z", Locale.ENGLISH).withZone(ZoneOffset.UTC);
    private static final Pattern LITERAL_PATTERN = Pattern.compile("\\{(\\d+)\\}$");

    private final ProtocolGatewayProperties props;
    private final MailApiClient api;
    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
    private final List<ServerSocket> sockets = new ArrayList<>();
    private volatile boolean running;
    private SSLContext ssl;

    public ProtocolServerManager(ProtocolGatewayProperties props, MailApiClient api) {
        this.props = props;
        this.api = api;
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        running = true;
        ssl = buildSsl();
        log.info("Protocol auth policy: requireTlsForAuth={}", props.requireTlsForAuth());
        start("SMTP", props.smtpPort(), false, this::smtp);
        start("POP3", props.pop3Port(), false, this::pop3);
        start("IMAP", props.imapPort(), false, this::imap);
        start("LMTP", props.lmtpPort(), false, this::lmtp);
        if (props.implicitTlsEnabled()) {
            start("SMTPS", props.smtpTlsPort(), true, this::smtp);
            start("POP3S", props.pop3TlsPort(), true, this::pop3);
            start("IMAPS", props.imapTlsPort(), true, this::imap);
            start("LMTPS", props.lmtpTlsPort(), true, this::lmtp);
        }
    }

    @Override
    public void destroy() {
        running = false;
        for (ServerSocket s : sockets) closeQuietly(s);
        pool.shutdownNow();
    }

    private void start(String name, int port, boolean tls, Handler h) throws IOException {
        if (port <= 0) return;
        if (tls && ssl == null) {
            log.warn("{} skipped: TLS not configured", name);
            return;
        }
        ServerSocket ss;
        if (tls) {
            SSLServerSocketFactory f = ssl.getServerSocketFactory();
            ss = f.createServerSocket(port, 50, InetAddress.getByName(props.bindHost()));
        } else {
            ss = new ServerSocket(port, 50, InetAddress.getByName(props.bindHost()));
        }
        sockets.add(ss);
        pool.submit(() -> accept(ss, h));
        log.info("{} started on {}:{} ({})", name, props.bindHost(), port, tls ? "tls" : "plain");
    }

    private void accept(ServerSocket ss, Handler h) {
        while (running) {
            try {
                Socket s = ss.accept();
                pool.submit(() -> client(s, h));
            } catch (IOException e) {
                if (running) log.warn("accept error: {}", e.getMessage());
            }
        }
    }

    private void client(Socket s, Handler h) {
        try (s) {
            s.setSoTimeout(120_000);
            h.handle(new Io(s));
        } catch (Exception e) {
            log.debug("client done: {}", e.getMessage());
        }
    }

    private void pop3(Io io) throws IOException {
        io.w("+OK PochtaDiplom POP3 ready");
        String user = null;
        AuthSession session = null;
        List<MailItem> msgs = List.of();
        Set<Integer> deleted = new HashSet<>();
        for (;;) {
            String l = io.r();
            if (l == null) return;
            String[] p = l.trim().split("\\s+", 3);
            String c = p[0].toUpperCase(Locale.ROOT);
            switch (c) {
                case "CAPA" -> { io.w("+OK"); io.w("USER"); io.w("UIDL"); io.w("TOP"); io.w("AUTH PLAIN"); if (stls(io)) io.w("STLS"); io.w("."); }
                case "STLS" -> { if (!stls(io) || session != null) io.w("-ERR"); else { io.w("+OK Begin TLS"); io.tls(ssl); } }
                case "AUTH" -> {
                    if (!authAllowed(io)) { io.w("-ERR TLS required"); continue; }
                    if (p.length < 2 || !"PLAIN".equalsIgnoreCase(p[1])) { io.w("-ERR"); continue; }
                    String blob = p.length >= 3 ? p[2] : "";
                    if (blob.isBlank()) { io.w("+"); blob = io.r(); }
                    try { var a = dec(blob); session = api.authenticateLocal(a[0], a[1]); msgs = api.inbox(session); io.w("+OK"); } catch (Exception e) { io.w("-ERR"); }
                }
                case "USER" -> { if (p.length < 2) io.w("-ERR"); else { user = p[1]; io.w("+OK"); } }
                case "PASS" -> {
                    if (!authAllowed(io)) { io.w("-ERR TLS required"); continue; }
                    if (user == null || p.length < 2) { io.w("-ERR"); continue; }
                    try { session = api.authenticateLocal(user, p[1]); msgs = api.inbox(session); deleted.clear(); io.w("+OK"); } catch (Exception e) { io.w("-ERR"); }
                }
                case "STAT" -> io.w(session == null ? "-ERR" : "+OK " + alive(msgs, deleted) + " " + size(msgs, deleted));
                case "LAST" -> io.w("+OK 0");
                case "LIST" -> listPop3(io, session, msgs, deleted, p);
                case "UIDL" -> uidl(io, session, msgs, deleted, p);
                case "RETR" -> retr(io, session, msgs, deleted, p);
                case "TOP" -> top(io, session, msgs, deleted, p);
                case "DELE" -> { int i = idx(p, 1); if (session == null || !ok(msgs, i)) io.w("-ERR"); else { deleted.add(i); io.w("+OK"); } }
                case "NOOP" -> io.w("+OK");
                case "RSET" -> { deleted.clear(); io.w("+OK"); }
                case "QUIT" -> { io.w("+OK goodbye"); return; }
                default -> io.w("-ERR");
            }
        }
    }

    private void imap(Io io) throws IOException {
        io.w("* OK PochtaDiplom IMAP4rev1 ready");
        AuthSession session = null;
        List<MailItem> selected = List.of();
        MailFolder selectedFolder = MailFolder.INBOX;
        Set<Long> deletedUids = new HashSet<>();
        boolean selectedReadOnly = false;
        for (;;) {
            String l = io.r();
            if (l == null) return;
            int sp = l.indexOf(' ');
            if (sp < 1) { io.w("* BAD"); continue; }
            String tag = l.substring(0, sp);
            String body = l.substring(sp + 1).trim();
            String cmd = tok(body).toUpperCase(Locale.ROOT);
            switch (cmd) {
                case "CAPABILITY" -> {
                    io.w("* CAPABILITY IMAP4rev1 AUTH=PLAIN UIDPLUS IDLE NAMESPACE MOVE ID ENABLE UNSELECT" + (stls(io) ? " STARTTLS" : ""));
                    io.w(tag + " OK");
                }
                case "STARTTLS" -> { if (!stls(io) || session != null) io.w(tag + " NO"); else { io.w(tag + " OK Begin TLS"); io.tls(ssl); } }
                case "NOOP" -> io.w(tag + " OK");
                case "NAMESPACE" -> {
                    if (session == null) io.w(tag + " NO");
                    else {
                        io.w("* NAMESPACE ((\"\" \"/\")) NIL NIL");
                        io.w(tag + " OK");
                    }
                }
                case "ID" -> {
                    if (session == null) io.w(tag + " NO");
                    else {
                        io.w("* ID (\"name\" \"PochtaDiplom\" \"version\" \"1.0\")");
                        io.w(tag + " OK");
                    }
                }
                case "ENABLE" -> {
                    if (session == null) io.w(tag + " NO");
                    else {
                        io.w("* ENABLED UTF8=ACCEPT");
                        io.w(tag + " OK");
                    }
                }
                case "IDLE" -> {
                    if (session == null) {
                        io.w(tag + " NO");
                    } else {
                        io.w("+ idling");
                        while (true) {
                            String done = io.r();
                            if (done == null) return;
                            if ("DONE".equalsIgnoreCase(done.trim())) break;
                        }
                        io.w(tag + " OK IDLE terminated");
                    }
                }
                case "LOGOUT" -> { io.w("* BYE"); io.w(tag + " OK"); return; }
                case "LOGIN" -> {
                    if (!authAllowed(io)) { io.w(tag + " NO [PRIVACYREQUIRED] TLS required"); continue; }
                    var a = atoms(body.substring("LOGIN".length()).trim());
                    if (a.size() < 2) { io.w(tag + " BAD"); continue; }
                    try { session = api.authenticateLocal(a.get(0), a.get(1)); selected = List.of(); io.w(tag + " OK"); } catch (Exception e) { io.w(tag + " NO"); }
                }
                case "AUTHENTICATE" -> {
                    if (!authAllowed(io)) { io.w(tag + " NO [PRIVACYREQUIRED] TLS required"); continue; }
                    if (!body.toUpperCase(Locale.ROOT).contains("PLAIN")) { io.w(tag + " NO"); continue; }
                    io.w("+");
                    try { var a = dec(io.r()); session = api.authenticateLocal(a[0], a[1]); selected = List.of(); io.w(tag + " OK"); } catch (Exception e) { io.w(tag + " NO"); }
                }
                case "LIST", "LSUB" -> {
                    if (session == null) io.w(tag + " NO");
                    else {
                        io.w("* LIST (\\HasNoChildren) \"/\" \"INBOX\"");
                        io.w("* LIST (\\HasNoChildren) \"/\" \"Sent\"");
                        io.w("* LIST (\\HasNoChildren) \"/\" \"Drafts\"");
                        io.w(tag + " OK");
                    }
                }
                case "SUBSCRIBE", "UNSUBSCRIBE" -> { if (session == null) io.w(tag + " NO"); else io.w(tag + " OK"); }
                case "CHECK" -> {
                    if (session == null) io.w(tag + " NO");
                    else io.w(tag + " OK");
                }
                case "UNSELECT" -> {
                    if (session == null) {
                        io.w(tag + " NO");
                    } else {
                        selected = List.of();
                        deletedUids.clear();
                        selectedReadOnly = false;
                        io.w(tag + " OK");
                    }
                }
                case "EXPUNGE" -> {
                    if (session == null) {
                        io.w(tag + " NO");
                    } else if (selectedReadOnly) {
                        io.w(tag + " NO [READ-ONLY]");
                    } else {
                        selected = expungeSessionDeleted(io, selected, deletedUids);
                        io.w("* " + selected.size() + " EXISTS");
                        io.w(tag + " OK");
                    }
                }
                case "CLOSE" -> {
                    if (session == null) {
                        io.w(tag + " NO");
                    } else {
                        if (!selectedReadOnly) {
                            selected = expungeSessionDeleted(io, selected, deletedUids);
                        }
                        selected = List.of();
                        deletedUids.clear();
                        selectedReadOnly = false;
                        io.w(tag + " OK");
                    }
                }
                case "CREATE", "DELETE", "RENAME" -> { if (session == null) io.w(tag + " NO"); else io.w(tag + " NO [CANNOT] Only INBOX is supported"); }
                case "SELECT", "EXAMINE" -> {
                    if (session == null) io.w(tag + " NO");
                    else {
                        var a = atoms(body.substring(cmd.length()).trim());
                        if (a.isEmpty()) { io.w(tag + " BAD"); continue; }
                        selectedFolder = parseFolder(a.get(0));
                        selected = loadFolder(session, selectedFolder);
                        deletedUids.clear();
                        selectedReadOnly = "EXAMINE".equals(cmd);
                        long unseen = selected.stream().filter(m -> !m.seen()).count();
                        io.w("* " + selected.size() + " EXISTS");
                        io.w("* 0 RECENT");
                        io.w("* OK [UNSEEN " + (unseen > 0 ? 1 : 0) + "]");
                        io.w("* OK [UIDVALIDITY 1]");
                        io.w("* OK [UIDNEXT " + (selected.size() + 1) + "]");
                        io.w(tag + " OK [" + selectedFolder.name() + " selected]");
                    }
                }
                case "STATUS" -> {
                    if (session == null) io.w(tag + " NO");
                    else {
                        var a = atoms(body.substring("STATUS".length()).trim());
                        if (a.isEmpty()) { io.w(tag + " BAD"); continue; }
                        MailFolder f = parseFolder(a.get(0));
                        var items = loadFolder(session, f);
                        long unseen = items.stream().filter(m -> !m.seen()).count();
                        io.w("* STATUS " + normalizeMailboxName(a.get(0)) + " (MESSAGES " + items.size() + " RECENT 0 UNSEEN " + unseen + " UIDNEXT " + (items.size() + 1) + " UIDVALIDITY 1)");
                        io.w(tag + " OK");
                    }
                }
                case "APPEND" -> {
                    if (session == null) {
                        io.w(tag + " NO");
                    } else {
                        String appendArgs = body.substring("APPEND".length()).trim();
                        var a = atoms(appendArgs);
                        if (a.isEmpty()) { io.w(tag + " BAD"); continue; }
                        MailFolder f = parseFolder(a.get(0));
                        AppendOptions appendOptions = parseAppendOptions(appendArgs);
                        if (appendOptions.badSyntax()) { io.w(tag + " BAD"); continue; }
                        String raw = "";
                        int literalSize = parseLiteralSize(appendArgs);
                        if (literalSize >= 0) {
                            io.w("+ Ready for literal data");
                            raw = io.readChars(literalSize);
                            io.consumeCrlf();
                        } else if (a.size() >= 2) {
                            raw = a.get(a.size() - 1);
                        }
                        ParsedMessage parsed = parseMessage(raw);
                        boolean ok = api.appendImported(
                                session,
                                f,
                                parsed.from(),
                                parsed.to(),
                                parsed.subject(),
                                parsed.body(),
                                appendOptions.seen()
                        );
                        if (!ok) {
                            io.w(tag + " NO [TRYCREATE]");
                            continue;
                        }
                        selected = loadFolder(session, selectedFolder);
                        io.w("* " + selected.size() + " EXISTS");
                        io.w(tag + " OK [APPENDUID 1 " + selected.size() + "]");
                    }
                }
                case "SEARCH" -> search(io, tag, session, selected, body, false, selectedFolder, deletedUids);
                case "UID" -> {
                    String sub = body.substring(3).trim();
                    String sc = tok(sub).toUpperCase(Locale.ROOT);
                    if ("SEARCH".equals(sc)) search(io, tag, session, selected, sub, true, selectedFolder, deletedUids);
                    else if ("FETCH".equals(sc)) fetchUid(io, tag, session, selected, sub, selectedFolder, deletedUids);
                    else if ("STORE".equals(sc)) storeUid(io, tag, session, selected, sub, selectedFolder, deletedUids, selectedReadOnly);
                    else if ("COPY".equals(sc)) copyUid(io, tag, session, selected, sub, selectedFolder);
                    else if ("MOVE".equals(sc)) selected = moveUid(io, tag, session, selected, sub, selectedFolder, deletedUids, selectedReadOnly);
                    else if ("EXPUNGE".equals(sc)) selected = uidExpunge(io, tag, session, selected, sub, selectedFolder, deletedUids, selectedReadOnly);
                    else io.w(tag + " BAD");
                }
                case "FETCH" -> fetchSeq(io, tag, session, selected, body.substring("FETCH".length()).trim(), deletedUids);
                case "STORE" -> store(io, tag, session, selected, body.substring("STORE".length()).trim(), selectedFolder, deletedUids, selectedReadOnly);
                case "COPY" -> copySeq(io, tag, session, selected, body.substring("COPY".length()).trim(), selectedFolder);
                case "MOVE" -> selected = moveSeq(io, tag, session, selected, body.substring("MOVE".length()).trim(), selectedFolder, deletedUids, selectedReadOnly);
                default -> io.w(tag + " BAD");
            }
        }
    }

    private void lmtp(Io io) throws IOException {
        io.w("220 PochtaDiplom LMTP ready");
        AuthSession session = null;
        String sender = "";
        List<String> rcpt = new ArrayList<>();
        boolean greeted = false;
        for (;;) {
            String l = io.r();
            if (l == null) return;
            String trimmed = l.trim();
            String u = trimmed.toUpperCase(Locale.ROOT);
            if (u.startsWith("LHLO")) {
                greeted = true;
                io.w("250-protocol-gateway");
                io.w("250-AUTH PLAIN");
                if (stls(io)) io.w("250-STARTTLS");
                io.w("250 8BITMIME");
                continue;
            }
            if (u.equals("STARTTLS")) {
                if (!stls(io) || session != null) io.w("454 4.7.0 TLS not available");
                else {
                    io.w("220 2.0.0 Ready to start TLS");
                    io.tls(ssl);
                    greeted = false;
                }
                continue;
            }
            if (u.startsWith("AUTH PLAIN")) {
                if (!authAllowed(io)) {
                    io.w("538 5.7.11 Encryption required for requested authentication mechanism");
                    continue;
                }
                String[] p = trimmed.split("\\s+", 3);
                String b = p.length >= 3 ? p[2] : "";
                if (b.isBlank()) {
                    io.w("334");
                    b = io.r();
                }
                try {
                    var a = dec(b);
                    session = api.authenticateLocal(a[0], a[1]);
                    io.w("235 2.7.0 Authentication successful");
                } catch (Exception e) {
                    io.w("535 5.7.8 Authentication failed");
                }
                continue;
            }
            if (u.startsWith("MAIL FROM:")) {
                if (!greeted) {
                    io.w("503 5.5.1 Send LHLO first");
                } else if (session == null) {
                    io.w("530 5.7.0 Authentication required");
                } else {
                    sender = addr(trimmed.substring(10));
                    if (sender.isBlank()) {
                        io.w("501 5.1.7 Bad sender address syntax");
                    } else {
                        rcpt.clear();
                        io.w("250 2.1.0 Sender OK");
                    }
                }
                continue;
            }
            if (u.startsWith("RCPT TO:")) {
                if (session == null) {
                    io.w("530 5.7.0 Authentication required");
                } else if (sender.isBlank()) {
                    io.w("503 5.5.1 Need MAIL FROM first");
                } else {
                    String recipient = addr(trimmed.substring(8));
                    if (recipient.isBlank()) io.w("501 5.1.3 Bad recipient address syntax");
                    else {
                        rcpt.add(recipient);
                        io.w("250 2.1.5 Recipient OK");
                    }
                }
                continue;
            }
            if (u.equals("DATA")) {
                if (session == null) { io.w("530 5.7.0 Authentication required"); continue; }
                if (sender.isBlank()) { io.w("503 5.5.1 Need MAIL FROM first"); continue; }
                if (rcpt.isEmpty()) { io.w("503 5.5.1 Need RCPT TO first"); continue; }
                io.w("354 End data with <CR><LF>.<CR><LF>");
                StringBuilder sb = new StringBuilder(); String r;
                while ((r = io.r()) != null) { if (".".equals(r)) break; sb.append(r.startsWith("..") ? r.substring(1) : r).append("\r\n"); }
                String[] pb = parseData(sb.toString());
                try { String s = sender.isBlank() ? session.mailbox() : sender; api.sendViaLmtp(new AuthSession(session.token(), s, session.username()), rcpt, pb[0].isBlank() ? "(no subject)" : pb[0], pb[1]); for (int i = 0; i < rcpt.size(); i++) io.w("250 2.1.5 Message accepted"); } catch (Exception e) { for (int i = 0; i < rcpt.size(); i++) io.w("550 5.1.0 Message rejected"); }
                rcpt.clear(); continue;
            }
            if (u.equals("RSET")) { sender = ""; rcpt.clear(); io.w("250 2.0.0 Reset state"); continue; }
            if (u.startsWith("VRFY") || u.startsWith("EXPN")) { io.w("252 2.5.2 Cannot verify user"); continue; }
            if (u.startsWith("HELP")) { io.w("214 2.0.0 Supported: LHLO AUTH MAIL RCPT DATA RSET NOOP QUIT STARTTLS"); continue; }
            if (u.equals("NOOP")) { io.w("250 2.0.0 OK"); continue; }
            if (u.equals("QUIT")) { io.w("221 2.0.0 Bye"); return; }
            io.w("500 5.5.2 Command not recognized");
        }
    }

    private void smtp(Io io) throws IOException {
        io.w("220 PochtaDiplom SMTP ready");
        AuthSession session = null;
        String sender = "";
        List<String> rcpt = new ArrayList<>();
        String authLoginUser = null;
        boolean greeted = false;

        for (;;) {
            String l = io.r();
            if (l == null) return;
            String trimmed = l.trim();
            String u = trimmed.toUpperCase(Locale.ROOT);

            if (authLoginUser != null) {
                try {
                    if (!authAllowed(io)) { io.w("538 5.7.11 Encryption required for requested authentication mechanism"); authLoginUser = null; continue; }
                    String password = decodeText(trimmed);
                    session = api.authenticateLocal(authLoginUser, password);
                    io.w("235 2.7.0 Authentication successful");
                } catch (Exception e) {
                    io.w("535 5.7.8 Authentication failed");
                }
                authLoginUser = null;
                continue;
            }

            if (u.startsWith("EHLO") || u.startsWith("HELO")) {
                greeted = true;
                io.w("250-protocol-gateway");
                io.w("250-AUTH PLAIN LOGIN");
                if (stls(io)) io.w("250-STARTTLS");
                io.w("250 SIZE 52428800");
                continue;
            }
            if (u.equals("STARTTLS")) {
                if (!stls(io) || session != null) io.w("454 4.7.0 TLS not available");
                else {
                    io.w("220 2.0.0 Ready to start TLS");
                    io.tls(ssl);
                    greeted = false;
                }
                continue;
            }
            if (u.startsWith("AUTH PLAIN")) {
                if (!authAllowed(io)) { io.w("538 5.7.11 Encryption required for requested authentication mechanism"); continue; }
                String[] p = trimmed.split("\\s+", 3);
                String b = p.length >= 3 ? p[2] : "";
                if (b.isBlank()) {
                    io.w("334");
                    b = io.r();
                }
                try {
                    var a = dec(b);
                    session = api.authenticateLocal(a[0], a[1]);
                    io.w("235 2.7.0 Authentication successful");
                } catch (Exception e) {
                    io.w("535 5.7.8 Authentication failed");
                }
                continue;
            }
            if (u.startsWith("AUTH LOGIN")) {
                if (!authAllowed(io)) { io.w("538 5.7.11 Encryption required for requested authentication mechanism"); continue; }
                String[] p = trimmed.split("\\s+", 3);
                String username;
                if (p.length >= 3 && !p[2].isBlank()) {
                    username = decodeText(p[2]);
                } else {
                    io.w("334 VXNlcm5hbWU6");
                    username = decodeText(io.r());
                }
                authLoginUser = username;
                io.w("334 UGFzc3dvcmQ6");
                continue;
            }
            if (u.startsWith("MAIL FROM:")) {
                if (!greeted) {
                    io.w("503 5.5.1 Send EHLO/HELO first");
                } else if (session == null) {
                    io.w("530 5.7.0 Authentication required");
                } else {
                    sender = addr(trimmed.substring(10));
                    if (sender.isBlank()) {
                        io.w("501 5.1.7 Bad sender address syntax");
                    } else {
                        rcpt.clear();
                        io.w("250 2.1.0 Sender OK");
                    }
                }
                continue;
            }
            if (u.startsWith("RCPT TO:")) {
                if (session == null) {
                    io.w("530 5.7.0 Authentication required");
                } else if (sender.isBlank()) {
                    io.w("503 5.5.1 Need MAIL FROM first");
                } else {
                    String recipient = addr(trimmed.substring(8));
                    if (recipient.isBlank()) io.w("501 5.1.3 Bad recipient address syntax");
                    else {
                        rcpt.add(recipient);
                        io.w("250 2.1.5 Recipient OK");
                    }
                }
                continue;
            }
            if (u.equals("DATA")) {
                if (session == null) {
                    io.w("530 5.7.0 Authentication required");
                    continue;
                }
                if (sender.isBlank()) {
                    io.w("503 5.5.1 Need MAIL FROM first");
                    continue;
                }
                if (rcpt.isEmpty()) {
                    io.w("503 5.5.1 Need RCPT TO first");
                    continue;
                }
                io.w("354 End data with <CR><LF>.<CR><LF>");
                StringBuilder sb = new StringBuilder();
                String r;
                while ((r = io.r()) != null) {
                    if (".".equals(r)) break;
                    sb.append(r.startsWith("..") ? r.substring(1) : r).append("\r\n");
                }
                String[] pb = parseData(sb.toString());
                try {
                    String s = sender.isBlank() ? session.mailbox() : sender;
                    api.sendViaLmtp(new AuthSession(session.token(), s, session.username()), rcpt, pb[0].isBlank() ? "(no subject)" : pb[0], pb[1]);
                    io.w("250 2.0.0 Message accepted for delivery");
                } catch (Exception e) {
                    io.w("550 5.1.0 Message rejected");
                }
                rcpt.clear();
                continue;
            }
            if (u.equals("RSET")) {
                sender = "";
                rcpt.clear();
                io.w("250 2.0.0 Reset state");
                continue;
            }
            if (u.equals("NOOP")) {
                io.w("250 2.0.0 OK");
                continue;
            }
            if (u.startsWith("VRFY")) {
                io.w("252 2.0.0 Cannot VRFY user, try RCPT TO");
                continue;
            }
            if (u.startsWith("EXPN")) {
                io.w("252 2.5.2 Cannot EXPN");
                continue;
            }
            if (u.startsWith("HELP")) {
                io.w("214 2.0.0 Supported: EHLO HELO AUTH MAIL RCPT DATA RSET NOOP VRFY EXPN QUIT STARTTLS");
                continue;
            }
            if (u.equals("QUIT")) {
                io.w("221 2.0.0 Bye");
                return;
            }
            io.w("500 5.5.2 Command not recognized");
        }
    }

    private void search(Io io, String tag, AuthSession s, List<MailItem> selected, String body, boolean byUid, MailFolder folder, Set<Long> deletedUids) throws IOException {
        if (s == null) { io.w(tag + " NO"); return; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        List<String> out = new ArrayList<>();
        String criteria = body.substring("SEARCH".length()).trim();
        SearchPrefix prefix = parseSearchPrefix(criteria);
        if (prefix.badCharset()) {
            io.w(tag + " NO [BADCHARSET (UTF-8 US-ASCII)] Unsupported charset");
            return;
        }
        String effectiveCriteria = prefix.criteria();
        for (int i = 0; i < src.size(); i++) {
            if (matchesSearch(src.get(i), effectiveCriteria, deletedUids.contains(src.get(i).id()))) {
                out.add(byUid ? String.valueOf(src.get(i).id()) : String.valueOf(i + 1));
            }
        }
        io.w("* SEARCH " + String.join(" ", out));
        io.w(tag + " OK");
    }

    private void fetchUid(Io io, String tag, AuthSession s, List<MailItem> selected, String sub, MailFolder folder, Set<Long> deletedUids) throws IOException {
        if (s == null) { io.w(tag + " NO"); return; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        String args = sub.substring("FETCH".length()).trim();
        String sequenceSet = firstAtom(args);
        List<Integer> indices = parseUidSet(sequenceSet, src);
        if (indices.isEmpty()) { io.w(tag + " NO"); return; }
        for (int index : indices) emitFetch(io, index + 1, src.get(index), args, deletedUids.contains(src.get(index).id()));
        io.w(tag + " OK");
    }

    private void fetchSeq(Io io, String tag, AuthSession s, List<MailItem> selected, String args, Set<Long> deletedUids) throws IOException {
        if (s == null) { io.w(tag + " NO"); return; }
        List<MailItem> src = selected;
        List<Integer> indices = parseSequenceSet(firstAtom(args), src.size());
        if (indices.isEmpty()) { io.w(tag + " NO"); return; }
        for (int i : indices) emitFetch(io, i + 1, src.get(i), args, deletedUids.contains(src.get(i).id()));
        io.w(tag + " OK");
    }

    private void store(
            Io io,
            String tag,
            AuthSession s,
            List<MailItem> selected,
            String args,
            MailFolder folder,
            Set<Long> deletedUids,
            boolean selectedReadOnly
    ) throws IOException {
        if (s == null) { io.w(tag + " NO"); return; }
        if (selectedReadOnly) { io.w(tag + " NO [READ-ONLY]"); return; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        List<Integer> indices = parseSequenceSet(firstAtom(args), src.size());
        if (indices.isEmpty()) { io.w(tag + " NO"); return; }
        StoreOperation operation = parseStoreOperation(args);
        String flags = args.toUpperCase(Locale.ROOT);
        if (folder == MailFolder.INBOX && (operation.seenRequested() && operation.affectsSeenAsSet())) {
            for (int idx : indices) api.markRead(s, src.get(idx).id());
            src = loadFolder(s, folder);
        }
        Map<Long, Integer> seqByUid = indexByUid(src);
        for (int idx : indices) {
            long uid = selected.isEmpty() ? src.get(idx).id() : selected.get(idx).id();
            applyDeletedFlag(deletedUids, uid, operation);
            Integer seq = seqByUid.get(uid);
            if (seq == null) continue;
            MailItem m = src.get(seq);
            if (!operation.silent()) {
                io.w("* " + (seq + 1) + " FETCH (FLAGS (" + formatFlags(m.seen(), deletedUids.contains(m.id())) + ") UID " + m.id() + ")");
            }
        }
        io.w(tag + " OK");
    }

    private void storeUid(
            Io io,
            String tag,
            AuthSession s,
            List<MailItem> selected,
            String sub,
            MailFolder folder,
            Set<Long> deletedUids,
            boolean selectedReadOnly
    ) throws IOException {
        if (s == null) { io.w(tag + " NO"); return; }
        if (selectedReadOnly) { io.w(tag + " NO [READ-ONLY]"); return; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        String args = sub.substring("STORE".length()).trim();
        List<Integer> indices = parseUidSet(firstAtom(args), src);
        if (indices.isEmpty()) { io.w(tag + " NO"); return; }
        StoreOperation operation = parseStoreOperation(args);
        if (folder == MailFolder.INBOX && (operation.seenRequested() && operation.affectsSeenAsSet())) {
            for (int idx : indices) api.markRead(s, src.get(idx).id());
            src = loadFolder(s, folder);
        }
        Map<Long, Integer> seqByUid = indexByUid(src);
        for (int idx : indices) {
            long uid = selected.isEmpty() ? src.get(idx).id() : selected.get(idx).id();
            applyDeletedFlag(deletedUids, uid, operation);
            Integer seq = seqByUid.get(uid);
            if (seq == null) continue;
            MailItem m = src.get(seq);
            if (!operation.silent()) {
                io.w("* " + (seq + 1) + " FETCH (FLAGS (" + formatFlags(m.seen(), deletedUids.contains(m.id())) + ") UID " + m.id() + ")");
            }
        }
        io.w(tag + " OK");
    }

    private void applyDeletedFlag(Set<Long> deletedUids, long uid, StoreOperation operation) {
        if (!operation.deletedReferenced()) {
            return;
        }
        if (operation.mode() == StoreMode.ADD) {
            deletedUids.add(uid);
            return;
        }
        if (operation.mode() == StoreMode.REMOVE) {
            deletedUids.remove(uid);
            return;
        }
        if (operation.deletedRequested()) {
            deletedUids.add(uid);
        } else {
            deletedUids.remove(uid);
        }
    }

    private void emitFetch(Io io, int seq, MailItem m, String args, boolean deleted) throws IOException {
        String trimmedArgs = safe(args).trim();
        String itemSpec = "";
        int split = trimmedArgs.indexOf(' ');
        if (split >= 0 && split < trimmedArgs.length() - 1) itemSpec = trimmedArgs.substring(split + 1).trim();
        if (itemSpec.startsWith("(") && itemSpec.endsWith(")") && itemSpec.length() > 2) {
            itemSpec = itemSpec.substring(1, itemSpec.length() - 1).trim();
        }
        String up = itemSpec.toUpperCase(Locale.ROOT);

        boolean macroFast = up.equals("FAST") || up.contains(" FAST ");
        boolean macroAll = up.equals("ALL") || up.contains(" ALL ");
        boolean macroFull = up.equals("FULL") || up.contains(" FULL ");

        boolean includeEnvelope = up.contains("ENVELOPE") || macroAll || macroFull;
        boolean includeInternalDate = up.contains("INTERNALDATE") || macroFast || macroAll || macroFull;
        boolean includeSize = up.contains("RFC822.SIZE") || macroFast || macroAll || macroFull;
        boolean includeBodyStructure = up.contains("BODYSTRUCTURE");

        boolean hasRfc822 = containsImapToken(up, "RFC822");
        boolean fullBody = hasRfc822 || up.contains("BODY[]") || up.contains("BODY.PEEK[]") || macroFull;
        boolean headerOnly = up.contains("BODY[HEADER]") || up.contains("BODY.PEEK[HEADER]");
        boolean textOnly = up.contains("BODY[TEXT]") || up.contains("BODY.PEEK[TEXT]");
        List<String> headerFields = parseHeaderFieldsRequest(itemSpec);
        boolean headerFieldsOnly = !headerFields.isEmpty();

        String full = render(m);
        List<String> items = new ArrayList<>();
        List<LiteralPart> literals = new ArrayList<>();

        items.add("FLAGS (" + formatFlags(m.seen(), deleted) + ")");
        items.add("UID " + m.id());
        if (includeInternalDate) items.add("INTERNALDATE " + formatInternalDate(m));
        if (includeSize) items.add("RFC822.SIZE " + full.getBytes(StandardCharsets.UTF_8).length);
        if (includeEnvelope) items.add("ENVELOPE " + buildEnvelope(m));
        if (includeBodyStructure) items.add("BODYSTRUCTURE " + buildBodyStructure(m));
        if (headerFieldsOnly) {
            String section = "BODY[HEADER.FIELDS (" + String.join(" ", headerFields) + ")]";
            literals.add(new LiteralPart(section, renderHeaderFields(m, headerFields)));
        } else if (headerOnly) {
            literals.add(new LiteralPart("BODY[HEADER]", renderHeader(m)));
        } else if (textOnly) {
            literals.add(new LiteralPart("BODY[TEXT]", safe(m.body())));
        } else if (fullBody) {
            String token = (up.contains("BODY[]") || up.contains("BODY.PEEK[]")) ? "BODY[]" : "RFC822";
            literals.add(new LiteralPart(token, full));
        }

        if (items.isEmpty() && literals.isEmpty()) {
            items.add("FLAGS (" + (m.seen() ? "\\Seen" : "") + ")");
            items.add("UID " + m.id());
        }

        io.raw("* " + seq + " FETCH (");
        boolean first = true;
        for (String item : items) {
            if (!first) io.raw(" ");
            io.raw(item);
            first = false;
        }
        for (LiteralPart literal : literals) {
            if (!first) io.raw(" ");
            int len = literal.payload().getBytes(StandardCharsets.UTF_8).length;
            io.raw(literal.item() + " {" + len + "}\r\n");
            io.raw(literal.payload() + "\r\n");
            first = false;
        }
        io.w(")");
    }

    private String formatInternalDate(MailItem m) {
        var instant = m.createdAt() == null ? java.time.Instant.now() : m.createdAt().toInstant();
        return "\"" + IMAP_INTERNAL_DATE.format(instant) + "\"";
    }

    private String buildEnvelope(MailItem m) {
        String date = m.createdAt() == null ? RFC_2822.format(java.time.Instant.now()) : RFC_2822.format(m.createdAt().toInstant());
        String subject = safe(m.subject());
        String messageId = "<" + m.id() + "@pochta.local>";
        String from = buildAddressList(safe(m.sender()));
        String to = buildAddressList(safe(m.recipient()));
        return "(" + imapQuoted(date) + " " + imapQuoted(subject) + " " + from + " " + from + " " + from + " " + to + " NIL NIL " + imapQuoted(messageId) + ")";
    }

    private String buildBodyStructure(MailItem m) {
        String body = safe(m.body());
        int octets = body.getBytes(StandardCharsets.UTF_8).length;
        int lines = body.isBlank() ? 0 : body.split("\\r?\\n", -1).length;
        return "(\"TEXT\" \"PLAIN\" (\"CHARSET\" \"UTF-8\") NIL NIL \"7BIT\" " + octets + " " + lines + ")";
    }

    private List<String> parseHeaderFieldsRequest(String itemSpec) {
        String up = safe(itemSpec).toUpperCase(Locale.ROOT);
        int marker = up.indexOf("HEADER.FIELDS");
        if (marker < 0) return List.of();
        int open = up.indexOf('(', marker);
        int close = up.indexOf(')', open + 1);
        if (open < 0 || close < 0 || close <= open + 1) return List.of();
        String inside = up.substring(open + 1, close).trim();
        if (inside.isBlank()) return List.of();
        return atoms(inside).stream().map(v -> v.replace("\"", "")).filter(v -> !v.isBlank()).toList();
    }

    private String renderHeaderFields(MailItem m, List<String> fields) {
        List<String> out = new ArrayList<>();
        for (String line : renderHeader(m).split("\\r?\\n")) {
            int sep = line.indexOf(':');
            if (sep <= 0) continue;
            String name = line.substring(0, sep).trim().toUpperCase(Locale.ROOT);
            if (fields.contains(name)) out.add(line);
        }
        return String.join("\r\n", out) + "\r\n";
    }

    private String buildAddressList(String mailbox) {
        String addr = safe(mailbox).trim();
        if (addr.isBlank()) return "NIL";
        int at = addr.indexOf('@');
        String local = at > 0 ? addr.substring(0, at) : addr;
        String domain = at > 0 && at < addr.length() - 1 ? addr.substring(at + 1) : "pochta.local";
        return "((NIL NIL " + imapQuoted(local) + " " + imapQuoted(domain) + "))";
    }

    private String imapQuoted(String value) {
        String v = safe(value).replace("\\", "\\\\").replace("\"", "\\\"");
        if (v.isBlank()) return "NIL";
        return "\"" + v + "\"";
    }

    private boolean containsImapToken(String value, String token) {
        return Pattern.compile("(^|[\\s(])" + Pattern.quote(token) + "([\\s)]|$)", Pattern.CASE_INSENSITIVE)
                .matcher(safe(value))
                .find();
    }

    private record LiteralPart(String item, String payload) {}
    private record AppendOptions(boolean seen, boolean badSyntax) {}
    private record SearchPrefix(String criteria, boolean badCharset) {}
    private enum StoreMode { REPLACE, ADD, REMOVE }
    private record StoreOperation(
            StoreMode mode,
            boolean silent,
            boolean deletedReferenced,
            boolean deletedRequested,
            boolean seenRequested,
            boolean flagsCommand
    ) {
        boolean affectsSeenAsSet() {
            if (!flagsCommand) return false;
            return mode != StoreMode.REMOVE;
        }
    }

    private void copySeq(Io io, String tag, AuthSession s, List<MailItem> selected, String args, MailFolder folder) throws IOException {
        if (s == null) { io.w(tag + " NO"); return; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        String raw = safe(args).trim();
        int sep = raw.indexOf(' ');
        if (sep < 1) { io.w(tag + " BAD"); return; }
        String idToken = raw.substring(0, sep).trim();
        String mailboxToken = raw.substring(sep + 1).trim();
        List<Integer> indices = parseSequenceSet(idToken, src.size());
        if (indices.isEmpty()) { io.w(tag + " NO"); return; }
        MailFolder target = parseFolder(mailboxToken);
        List<Long> copied = new ArrayList<>();
        for (int index : indices) {
            if (!copyMessage(s, src.get(index), target)) { io.w(tag + " NO [CANNOT]"); return; }
            copied.add(src.get(index).id());
        }
        io.w(tag + " OK [COPYUID 1 " + joinIds(copied) + " " + joinIds(copied) + "]");
    }

    private void copyUid(Io io, String tag, AuthSession s, List<MailItem> selected, String sub, MailFolder folder) throws IOException {
        if (s == null) { io.w(tag + " NO"); return; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        String raw = safe(sub.substring("COPY".length())).trim();
        int sep = raw.indexOf(' ');
        if (sep < 1) { io.w(tag + " BAD"); return; }
        String uidToken = raw.substring(0, sep).trim();
        String mailboxToken = raw.substring(sep + 1).trim();
        List<Integer> indices = parseUidSet(uidToken, src);
        if (indices.isEmpty()) { io.w(tag + " NO"); return; }
        MailFolder target = parseFolder(mailboxToken);
        List<Long> copied = new ArrayList<>();
        for (int index : indices) {
            if (!copyMessage(s, src.get(index), target)) { io.w(tag + " NO [CANNOT]"); return; }
            copied.add(src.get(index).id());
        }
        io.w(tag + " OK [COPYUID 1 " + joinIds(copied) + " " + joinIds(copied) + "]");
    }

    private List<MailItem> moveSeq(
            Io io,
            String tag,
            AuthSession s,
            List<MailItem> selected,
            String args,
            MailFolder folder,
            Set<Long> deletedUids,
            boolean selectedReadOnly
    ) throws IOException {
        if (s == null) { io.w(tag + " NO"); return selected; }
        if (selectedReadOnly) { io.w(tag + " NO [READ-ONLY]"); return selected; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        String raw = safe(args).trim();
        int sep = raw.indexOf(' ');
        if (sep < 1) { io.w(tag + " BAD"); return selected; }
        String idToken = raw.substring(0, sep).trim();
        String mailboxToken = raw.substring(sep + 1).trim();
        List<Integer> indices = parseSequenceSet(idToken, src.size());
        if (indices.isEmpty()) { io.w(tag + " NO"); return selected; }
        MailFolder target = parseFolder(mailboxToken);
        List<Long> copied = new ArrayList<>();
        for (int index : indices) {
            if (!copyMessage(s, src.get(index), target)) {
                io.w(tag + " NO [CANNOT]");
                return selected;
            }
            copied.add(src.get(index).id());
        }
        for (Long uid : copied) {
            deletedUids.add(uid);
        }
        List<MailItem> afterExpunge = expungeSessionDeleted(io, src, deletedUids);
        io.w("* " + afterExpunge.size() + " EXISTS");
        io.w(tag + " OK [COPYUID 1 " + joinIds(copied) + " " + joinIds(copied) + "]");
        return afterExpunge;
    }

    private List<MailItem> moveUid(
            Io io,
            String tag,
            AuthSession s,
            List<MailItem> selected,
            String sub,
            MailFolder folder,
            Set<Long> deletedUids,
            boolean selectedReadOnly
    ) throws IOException {
        if (s == null) { io.w(tag + " NO"); return selected; }
        if (selectedReadOnly) { io.w(tag + " NO [READ-ONLY]"); return selected; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        String raw = safe(sub.substring("MOVE".length())).trim();
        int sep = raw.indexOf(' ');
        if (sep < 1) { io.w(tag + " BAD"); return selected; }
        String uidToken = raw.substring(0, sep).trim();
        String mailboxToken = raw.substring(sep + 1).trim();
        List<Integer> indices = parseUidSet(uidToken, src);
        if (indices.isEmpty()) { io.w(tag + " NO"); return selected; }
        MailFolder target = parseFolder(mailboxToken);
        List<Long> copied = new ArrayList<>();
        for (int index : indices) {
            if (!copyMessage(s, src.get(index), target)) {
                io.w(tag + " NO [CANNOT]");
                return selected;
            }
            copied.add(src.get(index).id());
        }
        for (Long uid : copied) {
            deletedUids.add(uid);
        }
        List<MailItem> afterExpunge = expungeSessionDeleted(io, src, deletedUids);
        io.w("* " + afterExpunge.size() + " EXISTS");
        io.w(tag + " OK [COPYUID 1 " + joinIds(copied) + " " + joinIds(copied) + "]");
        return afterExpunge;
    }

    private List<MailItem> uidExpunge(
            Io io,
            String tag,
            AuthSession s,
            List<MailItem> selected,
            String sub,
            MailFolder folder,
            Set<Long> deletedUids,
            boolean selectedReadOnly
    ) throws IOException {
        if (s == null) { io.w(tag + " NO"); return selected; }
        if (selectedReadOnly) { io.w(tag + " NO [READ-ONLY]"); return selected; }
        List<MailItem> src = selected.isEmpty() ? loadFolder(s, folder) : selected;
        String uidSet = safe(sub.substring("EXPUNGE".length())).trim();
        if (uidSet.isBlank()) { io.w(tag + " BAD"); return selected; }
        List<Integer> indices = parseUidSet(uidSet, src);
        if (indices.isEmpty()) { io.w(tag + " NO"); return selected; }
        for (int index : indices) {
            deletedUids.add(src.get(index).id());
        }
        List<MailItem> afterExpunge = expungeSessionDeleted(io, src, deletedUids);
        io.w("* " + afterExpunge.size() + " EXISTS");
        io.w(tag + " OK");
        return afterExpunge;
    }

    private boolean copyMessage(AuthSession s, MailItem item, MailFolder target) {
        try {
            return api.appendImported(
                    s,
                    target,
                    item.sender(),
                    item.recipient(),
                    item.subject(),
                    item.body(),
                    item.seen()
            );
        } catch (Exception e) {
            return false;
        }
    }

    private void listPop3(Io io, AuthSession session, List<MailItem> msgs, Set<Integer> deleted, String[] p) throws IOException {
        if (session == null) { io.w("-ERR"); return; }
        if (p.length >= 2) {
            int i = idx(p, 1);
            if (!ok(msgs, i) || deleted.contains(i)) { io.w("-ERR"); return; }
            io.w("+OK " + (i + 1) + " " + (100 + safe(msgs.get(i).body()).length()));
            return;
        }
        io.w("+OK " + msgs.size() + " messages");
        for (int i = 0; i < msgs.size(); i++) if (!deleted.contains(i)) io.w((i + 1) + " " + (100 + safe(msgs.get(i).body()).length()));
        io.w(".");
    }

    private void uidl(Io io, AuthSession session, List<MailItem> msgs, Set<Integer> deleted, String[] p) throws IOException {
        if (session == null) { io.w("-ERR"); return; }
        if (p.length >= 2) {
            int i = idx(p, 1);
            if (!ok(msgs, i) || deleted.contains(i)) { io.w("-ERR"); return; }
            io.w("+OK " + (i + 1) + " " + msgs.get(i).id());
            return;
        }
        io.w("+OK");
        for (int i = 0; i < msgs.size(); i++) if (!deleted.contains(i)) io.w((i + 1) + " " + msgs.get(i).id());
        io.w(".");
    }

    private void retr(Io io, AuthSession session, List<MailItem> msgs, Set<Integer> deleted, String[] p) throws IOException {
        int i = idx(p, 1);
        if (session == null || !ok(msgs, i) || deleted.contains(i)) { io.w("-ERR"); return; }
        String m = render(msgs.get(i));
        io.w("+OK " + m.getBytes(StandardCharsets.UTF_8).length + " octets");
        for (String row : m.split("\\r?\\n")) io.w(row.startsWith(".") ? "." + row : row);
        io.w(".");
    }

    private void top(Io io, AuthSession session, List<MailItem> msgs, Set<Integer> deleted, String[] p) throws IOException {
        int i = idx(p, 1);
        int lines = p.length > 2 ? Math.max(parseInt(p[2]), 0) : 0;
        if (session == null || !ok(msgs, i) || deleted.contains(i)) { io.w("-ERR"); return; }
        String[] rows = render(msgs.get(i)).split("\\r?\\n");
        io.w("+OK");
        boolean body = false;
        int bodyCount = 0;
        for (String row : rows) {
            io.w(row);
            if (!body && row.isBlank()) { body = true; continue; }
            if (body) {
                bodyCount++;
                if (bodyCount >= lines) break;
            }
        }
        io.w(".");
    }

    private String render(MailItem m) {
        String date = m.createdAt() == null ? RFC_2822.format(java.time.Instant.now()) : RFC_2822.format(m.createdAt().toInstant());
        return "From: " + safe(m.sender()) + "\r\nTo: " + safe(m.recipient()) + "\r\nSubject: " + safe(m.subject()) + "\r\nDate: " + date + "\r\nMessage-ID: <" + m.id() + "@pochta.local>\r\n\r\n" + safe(m.body());
    }

    private String renderHeader(MailItem m) {
        String date = m.createdAt() == null ? RFC_2822.format(java.time.Instant.now()) : RFC_2822.format(m.createdAt().toInstant());
        return "From: " + safe(m.sender()) + "\r\nTo: " + safe(m.recipient()) + "\r\nSubject: " + safe(m.subject()) + "\r\nDate: " + date + "\r\nMessage-ID: <" + m.id() + "@pochta.local>";
    }

    private boolean matchesSearch(MailItem item, String criteria, boolean deleted) {
        List<String> tokens = new ArrayList<>(atoms(safe(criteria)));
        if (tokens.isEmpty()) return true;
        if ("CHARSET".equalsIgnoreCase(tokens.get(0)) && tokens.size() >= 2) {
            tokens = tokens.subList(2, tokens.size());
        }
        if (tokens.isEmpty()) return true;
        int[] pos = new int[]{0};
        while (pos[0] < tokens.size()) {
            if (!evalSearchKey(item, deleted, tokens, pos)) {
                return false;
            }
        }
        return true;
    }

    private boolean evalSearchKey(MailItem item, boolean deleted, List<String> tokens, int[] pos) {
        if (pos[0] >= tokens.size()) return true;
        String key = safe(tokens.get(pos[0]++)).toUpperCase(Locale.ROOT);
        return switch (key) {
            case "ALL" -> true;
            case "SEEN" -> item.seen();
            case "UNSEEN" -> !item.seen();
            case "DELETED" -> deleted;
            case "UNDELETED" -> !deleted;
            case "FROM" -> containsIgnoreCase(safe(item.sender()), nextToken(tokens, pos));
            case "TO" -> containsIgnoreCase(safe(item.recipient()), nextToken(tokens, pos));
            case "SUBJECT" -> containsIgnoreCase(safe(item.subject()), nextToken(tokens, pos));
            case "TEXT" -> containsIgnoreCase(safe(item.subject()) + "\n" + safe(item.body()), nextToken(tokens, pos));
            case "BODY" -> containsIgnoreCase(safe(item.body()), nextToken(tokens, pos));
            case "HEADER" -> evalHeaderSearch(item, tokens, pos);
            case "NOT" -> !evalSearchKey(item, deleted, tokens, pos);
            case "OR" -> {
                boolean left = evalSearchKey(item, deleted, tokens, pos);
                boolean right = evalSearchKey(item, deleted, tokens, pos);
                yield left || right;
            }
            default -> true;
        };
    }

    private boolean evalHeaderSearch(MailItem item, List<String> tokens, int[] pos) {
        String field = nextToken(tokens, pos);
        String value = nextToken(tokens, pos);
        if (field == null || value == null) return false;
        String upField = field.toUpperCase(Locale.ROOT);
        String actual = switch (upField) {
            case "FROM" -> safe(item.sender());
            case "TO" -> safe(item.recipient());
            case "SUBJECT" -> safe(item.subject());
            case "DATE" -> item.createdAt() == null ? "" : RFC_2822.format(item.createdAt().toInstant());
            case "MESSAGE-ID" -> "<" + item.id() + "@pochta.local>";
            default -> "";
        };
        return containsIgnoreCase(actual, value);
    }

    private String nextToken(List<String> tokens, int[] pos) {
        if (pos[0] >= tokens.size()) return null;
        return tokens.get(pos[0]++);
    }

    private boolean containsIgnoreCase(String haystack, String needle) {
        return safe(haystack).toLowerCase(Locale.ROOT).contains(safe(needle).toLowerCase(Locale.ROOT));
    }

    private AppendOptions parseAppendOptions(String appendArgs) {
        String argsNoLiteral = safe(appendArgs).replaceAll("\\{\\d+\\}\\s*$", "").trim();
        List<String> tokens = atoms(argsNoLiteral);
        if (tokens.size() <= 1) return new AppendOptions(false, false);

        int pos = 1;
        boolean seen = false;
        boolean badSyntax = false;

        if (pos < tokens.size() && tokens.get(pos).startsWith("(")) {
            StringBuilder flagsExpr = new StringBuilder(tokens.get(pos));
            while (!flagsExpr.toString().endsWith(")") && pos + 1 < tokens.size()) {
                pos++;
                flagsExpr.append(" ").append(tokens.get(pos));
            }
            if (!flagsExpr.toString().endsWith(")")) {
                badSyntax = true;
            } else {
                seen = flagsExpr.toString().toUpperCase(Locale.ROOT).contains("\\SEEN");
            }
        }
        return new AppendOptions(seen, badSyntax);
    }

    private SearchPrefix parseSearchPrefix(String criteria) {
        List<String> tokens = atoms(safe(criteria));
        if (tokens.size() < 2 || !"CHARSET".equalsIgnoreCase(tokens.get(0))) {
            return new SearchPrefix(criteria, false);
        }
        String charset = safe(tokens.get(1)).toUpperCase(Locale.ROOT);
        boolean supported = "UTF-8".equals(charset) || "US-ASCII".equals(charset);
        if (!supported) {
            return new SearchPrefix("", true);
        }
        String rest = tokens.size() > 2 ? String.join(" ", tokens.subList(2, tokens.size())) : "";
        return new SearchPrefix(rest, false);
    }

    private StoreOperation parseStoreOperation(String args) {
        List<String> tokens = atoms(safe(args));
        if (tokens.size() < 2) {
            return new StoreOperation(StoreMode.REPLACE, false, false, false, false, false);
        }
        String op = safe(tokens.get(1)).toUpperCase(Locale.ROOT);
        StoreMode mode = StoreMode.REPLACE;
        if (op.startsWith("+")) mode = StoreMode.ADD;
        else if (op.startsWith("-")) mode = StoreMode.REMOVE;
        boolean silent = op.contains(".SILENT");
        String upper = safe(args).toUpperCase(Locale.ROOT);
        boolean deletedReferenced = upper.contains("\\DELETED");
        boolean deletedRequested = deletedReferenced && !op.startsWith("-");
        boolean seenRequested = upper.contains("\\SEEN");
        return new StoreOperation(mode, silent, deletedReferenced, deletedRequested, seenRequested, op.contains("FLAGS"));
    }

    private List<MailItem> expungeSessionDeleted(Io io, List<MailItem> selected, Set<Long> deletedUids) throws IOException {
        if (selected.isEmpty() || deletedUids.isEmpty()) {
            deletedUids.clear();
            return selected;
        }
        List<MailItem> kept = new ArrayList<>();
        int seq = 1;
        for (MailItem item : selected) {
            if (deletedUids.contains(item.id())) {
                io.w("* " + seq + " EXPUNGE");
            } else {
                kept.add(item);
                seq++;
            }
        }
        deletedUids.clear();
        return kept;
    }

    private String formatFlags(boolean seen, boolean deleted) {
        List<String> flags = new ArrayList<>();
        if (seen) flags.add("\\Seen");
        if (deleted) flags.add("\\Deleted");
        return String.join(" ", flags);
    }

    private static int parseLiteralSize(String args) {
        Matcher matcher = LITERAL_PATTERN.matcher(safe(args).trim());
        if (!matcher.find()) return -1;
        return parseInt(matcher.group(1));
    }

    private static int alive(List<MailItem> l, Set<Integer> d) { int c = 0; for (int i = 0; i < l.size(); i++) if (!d.contains(i)) c++; return c; }
    private static int size(List<MailItem> l, Set<Integer> d) { int s = 0; for (int i = 0; i < l.size(); i++) if (!d.contains(i)) s += 100 + safe(l.get(i).body()).length(); return s; }
    private static boolean ok(List<?> l, int i) { return i >= 0 && i < l.size(); }
    private static int idx(String[] p, int i) { return p.length > i ? parseInt(p[i]) - 1 : -1; }
    private static int parseInt(String s) { try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (Exception e) { return -1; } }
    private static long parseLong(String s) { try { return Long.parseLong(s.replaceAll("[^0-9].*$", "")); } catch (Exception e) { return -1; } }
    private static String tok(String s) { int i = s.indexOf(' '); return i < 0 ? s : s.substring(0, i); }
    private static String firstAtom(String s) { return atoms(safe(s)).stream().findFirst().orElse(""); }
    private static List<Integer> parseSequenceSet(String token, int maxSize) {
        if (maxSize <= 0) return List.of();
        Set<Integer> out = new HashSet<>();
        for (String part : safe(token).split(",")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            if (p.contains(":")) {
                String[] r = p.split(":", 2);
                int a = "*".equals(r[0].trim()) ? maxSize : parseInt(r[0].trim());
                int b = "*".equals(r[1].trim()) ? maxSize : parseInt(r[1].trim());
                if (a <= 0 || b <= 0) continue;
                int from = Math.min(a, b);
                int to = Math.max(a, b);
                for (int i = from; i <= to; i++) if (i <= maxSize) out.add(i - 1);
                continue;
            }
            int v = "*".equals(p) ? maxSize : parseInt(p);
            if (v > 0 && v <= maxSize) out.add(v - 1);
        }
        return out.stream().sorted().toList();
    }
    private static List<Integer> parseUidSet(String token, List<MailItem> src) {
        if (src.isEmpty()) return List.of();
        long max = src.stream().mapToLong(MailItem::id).max().orElse(0L);
        List<long[]> ranges = new ArrayList<>();
        Set<Long> singles = new HashSet<>();
        for (String part : safe(token).split(",")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            if (p.contains(":")) {
                String[] r = p.split(":", 2);
                long a = "*".equals(r[0].trim()) ? max : parseLong(r[0].trim());
                long b = "*".equals(r[1].trim()) ? max : parseLong(r[1].trim());
                if (a <= 0 || b <= 0) continue;
                ranges.add(new long[]{Math.min(a, b), Math.max(a, b)});
                continue;
            }
            long v = "*".equals(p) ? max : parseLong(p);
            if (v > 0) singles.add(v);
        }
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < src.size(); i++) {
            long uid = src.get(i).id();
            if (singles.contains(uid)) {
                indices.add(i);
                continue;
            }
            for (long[] range : ranges) {
                if (uid >= range[0] && uid <= range[1]) {
                    indices.add(i);
                    break;
                }
            }
        }
        if (indices.isEmpty()) return parseSequenceSet(token, src.size());
        return indices;
    }
    private static Map<Long, Integer> indexByUid(List<MailItem> src) {
        return java.util.stream.IntStream.range(0, src.size()).boxed()
                .collect(Collectors.toMap(i -> src.get(i).id(), i -> i, (a, b) -> a));
    }
    private static String joinIds(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }
    private List<MailItem> loadFolder(AuthSession session, MailFolder folder) {
        return switch (folder) {
            case INBOX -> api.inbox(session);
            case SENT -> api.outbox(session);
            case DRAFTS -> api.drafts(session);
        };
    }
    private static MailFolder parseFolder(String value) {
        String v = normalizeMailboxName(value);
        return switch (v) {
            case "INBOX" -> MailFolder.INBOX;
            case "SENT", "SENT ITEMS", "OUTBOX" -> MailFolder.SENT;
            case "DRAFTS", "DRAFT" -> MailFolder.DRAFTS;
            default -> MailFolder.INBOX;
        };
    }
    private static String normalizeMailboxName(String value) {
        String v = safe(value).trim();
        if (v.startsWith("\"") && v.endsWith("\"") && v.length() > 1) v = v.substring(1, v.length() - 1);
        return v.toUpperCase(Locale.ROOT);
    }
    private static String safe(String s) { return s == null ? "" : s; }
    private static String addr(String s) { String v = s.trim(); if (v.startsWith("<") && v.endsWith(">") && v.length() > 1) v = v.substring(1, v.length() - 1); return v.trim().toLowerCase(Locale.ROOT); }
    private static String[] parseData(String raw) { String[] split = raw.split("\\r?\\n\\r?\\n", 2); String h = split.length > 0 ? split[0] : ""; String b = split.length > 1 ? split[1] : ""; String subj = ""; for (String line : h.split("\\r?\\n")) if (line.toLowerCase(Locale.ROOT).startsWith("subject:")) subj = line.substring(8).trim(); return new String[]{subj, b}; }
    private static ParsedMessage parseMessage(String raw) {
        String[] split = raw.split("\\r?\\n\\r?\\n", 2);
        String headers = split.length > 0 ? split[0] : "";
        String body = split.length > 1 ? split[1] : "";
        String subject = headerValue(headers, "subject");
        String from = parseMailbox(headerValue(headers, "from"));
        String to = parseMailbox(headerValue(headers, "to"));
        return new ParsedMessage(
                subject == null || subject.isBlank() ? "(no subject)" : subject,
                body == null || body.isBlank() ? "(empty)" : body,
                from == null ? "" : from,
                to == null ? "" : to
        );
    }
    private static String headerValue(String headers, String key) {
        for (String line : headers.split("\\r?\\n")) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith(key.toLowerCase(Locale.ROOT) + ":")) {
                return line.substring(key.length() + 1).trim();
            }
        }
        return "";
    }
    private static String parseMailbox(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return "";
        }
        String value = headerValue.trim();
        int lt = value.indexOf('<');
        int gt = value.indexOf('>');
        if (lt >= 0 && gt > lt) {
            return value.substring(lt + 1, gt).trim().toLowerCase(Locale.ROOT);
        }
        String token = value.split("\\s+")[0].replace("\"", "").trim();
        return token.toLowerCase(Locale.ROOT);
    }
    private record ParsedMessage(String subject, String body, String from, String to) { }
    private static List<String> atoms(String s) { List<String> out = new ArrayList<>(); StringBuilder cur = new StringBuilder(); boolean q = false; for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c == '"') { q = !q; continue; } if (Character.isWhitespace(c) && !q) { if (!cur.isEmpty()) { out.add(cur.toString()); cur.setLength(0); } continue; } cur.append(c); } if (!cur.isEmpty()) out.add(cur.toString()); return out; }
    private static String[] dec(String blob) { String decoded = new String(Base64.getDecoder().decode(blob), StandardCharsets.UTF_8); String[] p = decoded.split("\u0000", 3); return new String[]{p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : ""}; }
    private static String decodeText(String v) { return new String(Base64.getDecoder().decode(safe(v)), StandardCharsets.UTF_8); }
    private boolean stls(Io io) { return props.starttlsEnabled() && ssl != null && !(io.socket instanceof SSLSocket); }
    private boolean authAllowed(Io io) { return !props.requireTlsForAuth() || io.socket instanceof SSLSocket; }
    private static void closeQuietly(ServerSocket s) { try { s.close(); } catch (IOException ignored) {} }

    private SSLContext buildSsl() {
        if (!props.starttlsEnabled() && !props.implicitTlsEnabled()) return null;
        if (props.tlsKeystorePath() == null || props.tlsKeystorePath().isBlank() || props.tlsKeystorePassword() == null) {
            log.warn("TLS requested but keystore is not configured; TLS disabled");
            return null;
        }
        try {
            Path p = Path.of(props.tlsKeystorePath());
            if (!Files.exists(p)) { log.warn("TLS keystore not found: {}", p); return null; }
            String type = props.tlsKeystoreType() == null || props.tlsKeystoreType().isBlank() ? "PKCS12" : props.tlsKeystoreType();
            KeyStore ks = KeyStore.getInstance(type);
            try (var in = Files.newInputStream(p)) { ks.load(in, props.tlsKeystorePassword().toCharArray()); }
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(ks, props.tlsKeystorePassword().toCharArray());
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(kmf.getKeyManagers(), null, null);
            log.info("TLS context initialized from {}", p);
            return ctx;
        } catch (Exception e) {
            log.warn("TLS init failed: {}", e.getMessage());
            return null;
        }
    }

    private interface Handler { void handle(Io io) throws Exception; }

    private static class Io {
        private Socket socket;
        private BufferedReader r;
        private BufferedWriter w;

        private Io(Socket s) throws IOException {
            this.socket = s;
            this.r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            this.w = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
        }

        private String r() throws IOException { return r.readLine(); }
        private String readChars(int count) throws IOException {
            if (count <= 0) return "";
            char[] buffer = new char[count];
            int total = 0;
            while (total < count) {
                int read = r.read(buffer, total, count - total);
                if (read < 0) break;
                total += read;
            }
            return new String(buffer, 0, total);
        }
        private void consumeCrlf() throws IOException {
            r.mark(2);
            int c1 = r.read();
            if (c1 == '\n') return;
            if (c1 == '\r') {
                int c2 = r.read();
                if (c2 == '\n') return;
            }
            r.reset();
        }
        private void w(String v) throws IOException { w.write(v); w.write("\r\n"); w.flush(); }
        private void raw(String v) throws IOException { w.write(v); w.flush(); }

        private void tls(SSLContext ctx) throws IOException {
            SSLSocket s = (SSLSocket) ctx.getSocketFactory().createSocket(socket, socket.getInetAddress().getHostAddress(), socket.getPort(), true);
            s.setUseClientMode(false);
            s.startHandshake();
            this.socket = s;
            this.r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            this.w = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
        }
    }
}
