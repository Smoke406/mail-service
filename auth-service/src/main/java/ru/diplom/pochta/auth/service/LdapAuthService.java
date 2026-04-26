package ru.diplom.pochta.auth.service;

import java.util.Hashtable;
import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.SearchControls;
import javax.naming.directory.SearchResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LdapAuthService {

    private final String ldapUrl;
    private final String baseDn;
    private final String bindDn;
    private final String bindPassword;
    private final String userSearchFilter;

    public LdapAuthService(
            @Value("${app.ldap.url:ldap://localhost:389}") String ldapUrl,
            @Value("${app.ldap.base-dn:dc=mail,dc=local}") String baseDn,
            @Value("${app.ldap.bind-dn:cn=admin,dc=mail,dc=local}") String bindDn,
            @Value("${app.ldap.bind-password:admin}") String bindPassword,
            @Value("${app.ldap.user-search-filter:(|(uid={0})(mail={0}))}") String userSearchFilter
    ) {
        this.ldapUrl = ldapUrl;
        this.baseDn = baseDn;
        this.bindDn = bindDn;
        this.bindPassword = bindPassword;
        this.userSearchFilter = userSearchFilter;
    }

    public ExternalIdentity authenticate(String login, String password) {
        if (login == null || login.isBlank() || password == null || password.isBlank()) {
            throw new InvalidCredentialsException();
        }

        String userDn = findUserDn(login.trim());
        validateUserCredentials(userDn, password);

        String username = extractRdnValue(userDn, "uid");
        String email = findMail(userDn);
        return new ExternalIdentity(username == null ? login.trim() : username, email == null ? "" : email);
    }

    private String findUserDn(String login) {
        DirContext context = null;
        try {
            context = new InitialDirContext(baseEnv(bindDn, bindPassword));
            SearchControls controls = new SearchControls();
            controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
            String filter = userSearchFilter.replace("{0}", escapeLdap(login));
            NamingEnumeration<SearchResult> results = context.search(baseDn, filter, controls);
            if (!results.hasMore()) {
                throw new InvalidCredentialsException();
            }
            SearchResult result = results.next();
            return result.getNameInNamespace();
        } catch (Exception e) {
            throw new InvalidCredentialsException();
        } finally {
            closeContext(context);
        }
    }

    private String findMail(String userDn) {
        DirContext context = null;
        try {
            context = new InitialDirContext(baseEnv(bindDn, bindPassword));
            Attributes attrs = context.getAttributes(userDn);
            if (attrs.get("mail") != null) {
                Object value = attrs.get("mail").get();
                return value == null ? "" : value.toString();
            }
            return "";
        } catch (Exception e) {
            return "";
        } finally {
            closeContext(context);
        }
    }

    private void validateUserCredentials(String userDn, String password) {
        DirContext context = null;
        try {
            context = new InitialDirContext(baseEnv(userDn, password));
        } catch (Exception e) {
            throw new InvalidCredentialsException();
        } finally {
            closeContext(context);
        }
    }

    private void closeContext(DirContext context) {
        if (context == null) {
            return;
        }
        try {
            context.close();
        } catch (Exception ignored) {
        }
    }

    private Hashtable<String, String> baseEnv(String principal, String credentials) {
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        env.put(Context.PROVIDER_URL, ldapUrl);
        env.put(Context.SECURITY_AUTHENTICATION, "simple");
        env.put(Context.SECURITY_PRINCIPAL, principal);
        env.put(Context.SECURITY_CREDENTIALS, credentials);
        return env;
    }

    private String extractRdnValue(String dn, String rdnKey) {
        String[] parts = dn.split(",");
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.toLowerCase().startsWith(rdnKey.toLowerCase() + "=")) {
                return trimmed.substring(rdnKey.length() + 1);
            }
        }
        return null;
    }

    private String escapeLdap(String value) {
        return value
                .replace("\\", "\\5c")
                .replace("*", "\\2a")
                .replace("(", "\\28")
                .replace(")", "\\29")
                .replace("\u0000", "\\00");
    }
}
