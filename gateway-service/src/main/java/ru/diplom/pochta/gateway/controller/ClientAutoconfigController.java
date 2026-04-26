package ru.diplom.pochta.gateway.controller;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping
public class ClientAutoconfigController {
    private static final Pattern EMAIL_TAG_PATTERN = Pattern.compile("<EMailAddress>([^<]+)</EMailAddress>", Pattern.CASE_INSENSITIVE);

    private final String mailDomain;
    private final String displayName;
    private final String serverHost;
    private final int imapPort;
    private final int pop3Port;
    private final int smtpPort;
    private final String imapSocketType;
    private final String pop3SocketType;
    private final String smtpSocketType;

    public ClientAutoconfigController(
            @Value("${app.client-config.mail-domain:mail.local}") String mailDomain,
            @Value("${app.client-config.display-name:PochtaDiplom}") String displayName,
            @Value("${app.client-config.server-host:localhost}") String serverHost,
            @Value("${app.client-config.imap-port:1143}") int imapPort,
            @Value("${app.client-config.pop3-port:1110}") int pop3Port,
            @Value("${app.client-config.smtp-port:1025}") int smtpPort,
            @Value("${app.client-config.imap-socket-type:STARTTLS}") String imapSocketType,
            @Value("${app.client-config.pop3-socket-type:STARTTLS}") String pop3SocketType,
            @Value("${app.client-config.smtp-socket-type:STARTTLS}") String smtpSocketType
    ) {
        this.mailDomain = mailDomain;
        this.displayName = displayName;
        this.serverHost = serverHost;
        this.imapPort = imapPort;
        this.pop3Port = pop3Port;
        this.smtpPort = smtpPort;
        this.imapSocketType = normalizeSocketType(imapSocketType);
        this.pop3SocketType = normalizeSocketType(pop3SocketType);
        this.smtpSocketType = normalizeSocketType(smtpSocketType);
    }

    @GetMapping(value = "/.well-known/autoconfig/mail/config-v1.1.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String thunderbirdAutoconfig(@RequestParam(value = "emailaddress", required = false) String emailAddress) {
        String mailbox = normalizeMailbox(emailAddress);
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<clientConfig version=\"1.1\">\n"
                + "  <emailProvider id=\"" + xmlEscape(mailDomain) + "\">\n"
                + "    <domain>" + xmlEscape(mailDomain) + "</domain>\n"
                + "    <displayName>" + xmlEscape(displayName) + "</displayName>\n"
                + "    <displayShortName>" + xmlEscape(displayName) + "</displayShortName>\n"
                + "    <incomingServer type=\"imap\">\n"
                + "      <hostname>" + xmlEscape(serverHost) + "</hostname>\n"
                + "      <port>" + imapPort + "</port>\n"
                + "      <socketType>" + xmlEscape(imapSocketType) + "</socketType>\n"
                + "      <username>" + xmlEscape(mailbox) + "</username>\n"
                + "      <authentication>password-cleartext</authentication>\n"
                + "    </incomingServer>\n"
                + "    <incomingServer type=\"pop3\">\n"
                + "      <hostname>" + xmlEscape(serverHost) + "</hostname>\n"
                + "      <port>" + pop3Port + "</port>\n"
                + "      <socketType>" + xmlEscape(pop3SocketType) + "</socketType>\n"
                + "      <username>" + xmlEscape(mailbox) + "</username>\n"
                + "      <authentication>password-cleartext</authentication>\n"
                + "    </incomingServer>\n"
                + "    <outgoingServer type=\"smtp\">\n"
                + "      <hostname>" + xmlEscape(serverHost) + "</hostname>\n"
                + "      <port>" + smtpPort + "</port>\n"
                + "      <socketType>" + xmlEscape(smtpSocketType) + "</socketType>\n"
                + "      <username>" + xmlEscape(mailbox) + "</username>\n"
                + "      <authentication>password-cleartext</authentication>\n"
                + "    </outgoingServer>\n"
                + "  </emailProvider>\n"
                + "</clientConfig>\n";
    }

    @GetMapping(value = "/autodiscover/autodiscover.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String autodiscoverXml(@RequestParam(value = "email", required = false) String email) {
        String mailbox = normalizeMailbox(email);
        return buildAutodiscoverXml(mailbox);
    }

    @PostMapping(
            value = "/autodiscover/autodiscover.xml",
            consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE},
            produces = MediaType.APPLICATION_XML_VALUE
    )
    public String autodiscoverXmlPost(@RequestBody(required = false) String requestBody) {
        String mailbox = extractEmailFromAutodiscoverRequest(requestBody);
        return buildAutodiscoverXml(mailbox);
    }

    private String buildAutodiscoverXml(String mailbox) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<Autodiscover xmlns=\"http://schemas.microsoft.com/exchange/autodiscover/responseschema/2006\">\n"
                + "  <Response xmlns=\"http://schemas.microsoft.com/exchange/autodiscover/outlook/responseschema/2006a\">\n"
                + "    <Account>\n"
                + "      <AccountType>email</AccountType>\n"
                + "      <Action>settings</Action>\n"
                + "      <Protocol>\n"
                + "        <Type>IMAP</Type>\n"
                + "        <Server>" + xmlEscape(serverHost) + "</Server>\n"
                + "        <Port>" + imapPort + "</Port>\n"
                + "        <SSL>" + xmlEscape(socketTypeToSslFlag(imapSocketType)) + "</SSL>\n"
                + "        <LoginName>" + xmlEscape(mailbox) + "</LoginName>\n"
                + "      </Protocol>\n"
                + "      <Protocol>\n"
                + "        <Type>POP3</Type>\n"
                + "        <Server>" + xmlEscape(serverHost) + "</Server>\n"
                + "        <Port>" + pop3Port + "</Port>\n"
                + "        <SSL>" + xmlEscape(socketTypeToSslFlag(pop3SocketType)) + "</SSL>\n"
                + "        <LoginName>" + xmlEscape(mailbox) + "</LoginName>\n"
                + "      </Protocol>\n"
                + "      <Protocol>\n"
                + "        <Type>SMTP</Type>\n"
                + "        <Server>" + xmlEscape(serverHost) + "</Server>\n"
                + "        <Port>" + smtpPort + "</Port>\n"
                + "        <SSL>" + xmlEscape(socketTypeToSslFlag(smtpSocketType)) + "</SSL>\n"
                + "        <LoginName>" + xmlEscape(mailbox) + "</LoginName>\n"
                + "      </Protocol>\n"
                + "    </Account>\n"
                + "  </Response>\n"
                + "</Autodiscover>\n";
    }

    @GetMapping("/api/client-config/mail")
    public Map<String, Object> clientConfigJson(@RequestParam(value = "email", required = false) String email) {
        String mailbox = normalizeMailbox(email);
        return Map.of(
                "provider", displayName,
                "domain", mailDomain,
                "username", mailbox,
                "imap", Map.of(
                        "host", serverHost,
                        "port", imapPort,
                        "socketType", imapSocketType,
                        "auth", "password-cleartext"
                ),
                "pop3", Map.of(
                        "host", serverHost,
                        "port", pop3Port,
                        "socketType", pop3SocketType,
                        "auth", "password-cleartext"
                ),
                "smtp", Map.of(
                        "host", serverHost,
                        "port", smtpPort,
                        "socketType", smtpSocketType,
                        "auth", "password-cleartext"
                )
        );
    }

    private String normalizeMailbox(String value) {
        if (value == null || value.isBlank()) {
            return "%EMAILADDRESS%";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String extractEmailFromAutodiscoverRequest(String requestBody) {
        if (requestBody == null || requestBody.isBlank()) {
            return "%EMAILADDRESS%";
        }
        Matcher matcher = EMAIL_TAG_PATTERN.matcher(requestBody);
        if (matcher.find()) {
            return normalizeMailbox(matcher.group(1));
        }
        return "%EMAILADDRESS%";
    }

    private String normalizeSocketType(String value) {
        if (value == null || value.isBlank()) {
            return "STARTTLS";
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if ("SSL".equals(normalized)) {
            return "SSL";
        }
        if ("PLAIN".equals(normalized)) {
            return "PLAIN";
        }
        return "STARTTLS";
    }

    private String socketTypeToSslFlag(String socketType) {
        return "SSL".equalsIgnoreCase(socketType) ? "on" : "off";
    }

    private String xmlEscape(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
