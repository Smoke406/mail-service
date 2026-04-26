package ru.diplom.pochta.auth.service;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import javax.naming.Context;
import javax.naming.NameAlreadyBoundException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LdapBootstrapService implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(LdapBootstrapService.class);

    private final boolean enabled;
    private final String ldapUrl;
    private final String baseDn;
    private final String bindDn;
    private final String bindPassword;
    private final String rawUsers;

    public LdapBootstrapService(
            @Value("${app.ldap.bootstrap.enabled:true}") boolean enabled,
            @Value("${app.ldap.url:ldap://localhost:389}") String ldapUrl,
            @Value("${app.ldap.base-dn:dc=mail,dc=local}") String baseDn,
            @Value("${app.ldap.bind-dn:cn=admin,dc=mail,dc=local}") String bindDn,
            @Value("${app.ldap.bind-password:admin}") String bindPassword,
            @Value("${app.ldap.bootstrap.users:ldapdemo1|ldapdemo1@mail.local|Password123;ldapdemo2|ldapdemo2@mail.local|Password123}") String rawUsers
    ) {
        this.enabled = enabled;
        this.ldapUrl = ldapUrl;
        this.baseDn = baseDn;
        this.bindDn = bindDn;
        this.bindPassword = bindPassword;
        this.rawUsers = rawUsers;
    }

    @Override
    public void afterPropertiesSet() {
        if (!enabled) {
            return;
        }

        DirContext context = null;
        try {
            context = new InitialDirContext(baseEnv());
            ensureOu(context, "ou=people," + baseDn, "people");
            int created = 0;
            for (LdapSeedUser user : parseUsers(rawUsers)) {
                if (ensureUser(context, user)) {
                    created++;
                }
            }
            log.info("LDAP bootstrap completed. Created {} users", created);
        } catch (Exception ex) {
            log.warn("LDAP bootstrap failed: {}", ex.getMessage());
        } finally {
            if (context != null) {
                try {
                    context.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private boolean ensureUser(DirContext context, LdapSeedUser user) throws Exception {
        String userDn = "uid=" + user.username() + ",ou=people," + baseDn;
        try {
            context.getAttributes(userDn);
            return false;
        } catch (Exception ignored) {
        }

        Attributes attrs = new BasicAttributes(true);
        Attribute objectClass = new BasicAttribute("objectClass");
        objectClass.add("inetOrgPerson");
        objectClass.add("organizationalPerson");
        objectClass.add("person");
        objectClass.add("top");
        attrs.put(objectClass);
        attrs.put("uid", user.username());
        attrs.put("cn", user.username());
        attrs.put("sn", user.username());
        attrs.put("mail", user.email());
        attrs.put("userPassword", user.password());
        context.createSubcontext(userDn, attrs);
        return true;
    }

    private void ensureOu(DirContext context, String dn, String ouValue) throws Exception {
        try {
            context.getAttributes(dn);
            return;
        } catch (Exception ignored) {
        }

        Attributes attrs = new BasicAttributes(true);
        Attribute objectClass = new BasicAttribute("objectClass");
        objectClass.add("top");
        objectClass.add("organizationalUnit");
        attrs.put(objectClass);
        attrs.put("ou", ouValue);

        try {
            context.createSubcontext(dn, attrs);
        } catch (NameAlreadyBoundException ignored) {
        }
    }

    private Hashtable<String, String> baseEnv() {
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        env.put(Context.PROVIDER_URL, ldapUrl);
        env.put(Context.SECURITY_AUTHENTICATION, "simple");
        env.put(Context.SECURITY_PRINCIPAL, bindDn);
        env.put(Context.SECURITY_CREDENTIALS, bindPassword);
        return env;
    }

    private List<LdapSeedUser> parseUsers(String raw) {
        List<LdapSeedUser> users = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return users;
        }
        String[] chunks = raw.split(";");
        for (String chunk : chunks) {
            String[] parts = chunk.split("\\|");
            if (parts.length < 3) {
                continue;
            }
            String username = parts[0].trim();
            String email = parts[1].trim();
            String password = parts[2].trim();
            if (username.isEmpty() || email.isEmpty() || password.isEmpty()) {
                continue;
            }
            users.add(new LdapSeedUser(username, email, password));
        }
        return users;
    }

    private record LdapSeedUser(String username, String email, String password) {
    }
}
