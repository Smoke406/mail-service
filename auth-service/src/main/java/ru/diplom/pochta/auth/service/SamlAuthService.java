package ru.diplom.pochta.auth.service;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Iterator;
import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

@Service
public class SamlAuthService {

    private static final String STATUS_SUCCESS = "urn:oasis:names:tc:SAML:2.0:status:Success";

    private final boolean enabled;
    private final String trustedIssuer;
    private final String trustedAudience;
    private final long clockSkewSeconds;

    public SamlAuthService(
            @Value("${app.saml.enabled:false}") boolean enabled,
            @Value("${app.saml.trusted-issuer:}") String trustedIssuer,
            @Value("${app.saml.trusted-audience:}") String trustedAudience,
            @Value("${app.saml.clock-skew-seconds:120}") long clockSkewSeconds
    ) {
        this.enabled = enabled;
        this.trustedIssuer = normalize(trustedIssuer);
        this.trustedAudience = normalize(trustedAudience);
        this.clockSkewSeconds = Math.max(0, clockSkewSeconds);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public ExternalIdentity authenticate(String samlResponseBase64) {
        if (!enabled) {
            throw new IllegalArgumentException("SAML authentication is disabled");
        }
        if (samlResponseBase64 == null || samlResponseBase64.isBlank()) {
            throw new InvalidCredentialsException();
        }

        Document document = parseResponse(samlResponseBase64.trim());
        XPath xpath = buildXPath();
        validateStatus(xpath, document);
        validateIssuer(xpath, document);
        validateAudience(xpath, document);
        validateTimeWindow(xpath, document);

        String username = firstNonBlank(
                eval(xpath, document, "string(//saml:Attribute[@Name='preferred_username']/saml:AttributeValue[1])"),
                eval(xpath, document, "string(//saml:Attribute[@Name='username']/saml:AttributeValue[1])"),
                eval(xpath, document, "string(//saml:Attribute[@Name='uid']/saml:AttributeValue[1])"),
                eval(xpath, document, "string(//saml:NameID[1])")
        );

        String email = firstNonBlank(
                eval(xpath, document, "string(//saml:Attribute[@Name='email']/saml:AttributeValue[1])"),
                eval(xpath, document, "string(//saml:Attribute[@Name='mail']/saml:AttributeValue[1])"),
                eval(xpath, document, "string(//saml:Attribute[@Name='http://schemas.xmlsoap.org/ws/2005/05/identity/claims/emailaddress']/saml:AttributeValue[1])")
        );

        if (username.isBlank()) {
            throw new InvalidCredentialsException();
        }
        return new ExternalIdentity(username, email);
    }

    private Document parseResponse(String samlResponseBase64) {
        try {
            byte[] decoded;
            try {
                decoded = Base64.getDecoder().decode(samlResponseBase64);
            } catch (IllegalArgumentException ignored) {
                decoded = Base64.getUrlDecoder().decode(samlResponseBase64);
            }

            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new ByteArrayInputStream(decoded)));
        } catch (Exception ex) {
            throw new InvalidCredentialsException();
        }
    }

    private XPath buildXPath() {
        XPath xpath = XPathFactory.newInstance().newXPath();
        xpath.setNamespaceContext(new SamlNamespaceContext());
        return xpath;
    }

    private void validateStatus(XPath xpath, Document document) {
        String statusCode = eval(xpath, document, "string(/samlp:Response/samlp:Status/samlp:StatusCode/@Value)");
        if (!STATUS_SUCCESS.equals(statusCode)) {
            throw new InvalidCredentialsException();
        }
    }

    private void validateIssuer(XPath xpath, Document document) {
        if (trustedIssuer.isBlank()) {
            return;
        }
        String issuer = firstNonBlank(
                eval(xpath, document, "string(/samlp:Response/saml:Issuer)"),
                eval(xpath, document, "string(//saml:Assertion[1]/saml:Issuer)")
        );
        if (!trustedIssuer.equals(issuer)) {
            throw new InvalidCredentialsException();
        }
    }

    private void validateAudience(XPath xpath, Document document) {
        if (trustedAudience.isBlank()) {
            return;
        }
        NodeList audiences = evalNodes(xpath, document, "//saml:AudienceRestriction/saml:Audience");
        for (int i = 0; i < audiences.getLength(); i++) {
            Node node = audiences.item(i);
            if (trustedAudience.equals(normalize(node.getTextContent()))) {
                return;
            }
        }
        throw new InvalidCredentialsException();
    }

    private void validateTimeWindow(XPath xpath, Document document) {
        Instant now = Instant.now();
        Instant minAllowed = now.minusSeconds(clockSkewSeconds);
        Instant maxAllowed = now.plusSeconds(clockSkewSeconds);

        String conditionsNotBefore = eval(xpath, document, "string(//saml:Assertion[1]/saml:Conditions/@NotBefore)");
        String conditionsNotOnOrAfter = eval(xpath, document, "string(//saml:Assertion[1]/saml:Conditions/@NotOnOrAfter)");
        String subjectNotOnOrAfter = eval(xpath, document, "string(//saml:SubjectConfirmationData/@NotOnOrAfter)");

        if (!conditionsNotBefore.isBlank()) {
            Instant nb = parseInstant(conditionsNotBefore);
            if (nb != null && nb.isAfter(maxAllowed)) {
                throw new InvalidCredentialsException();
            }
        }
        if (!conditionsNotOnOrAfter.isBlank()) {
            Instant noa = parseInstant(conditionsNotOnOrAfter);
            if (noa != null && !noa.isAfter(minAllowed)) {
                throw new InvalidCredentialsException();
            }
        }
        if (!subjectNotOnOrAfter.isBlank()) {
            Instant subjectNoa = parseInstant(subjectNotOnOrAfter);
            if (subjectNoa != null && !subjectNoa.isAfter(minAllowed)) {
                throw new InvalidCredentialsException();
            }
        }
    }

    private String eval(XPath xpath, Document document, String expression) {
        try {
            String value = (String) xpath.evaluate(expression, document, XPathConstants.STRING);
            return normalize(value);
        } catch (Exception ex) {
            return "";
        }
    }

    private NodeList evalNodes(XPath xpath, Document document, String expression) {
        try {
            return (NodeList) xpath.evaluate(expression, document, XPathConstants.NODESET);
        } catch (Exception ex) {
            return emptyNodeList();
        }
    }

    private NodeList emptyNodeList() {
        try {
            Document empty = DocumentBuilderFactory.newInstance()
                    .newDocumentBuilder()
                    .parse(new InputSource(new ByteArrayInputStream("<empty/>".getBytes(StandardCharsets.UTF_8))));
            return empty.getDocumentElement().getChildNodes();
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot create empty node list", ex);
        }
    }

    private Instant parseInstant(String raw) {
        try {
            return Instant.parse(raw);
        } catch (Exception ex) {
            return null;
        }
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private static final class SamlNamespaceContext implements NamespaceContext {
        @Override
        public String getNamespaceURI(String prefix) {
            return switch (prefix) {
                case "samlp" -> "urn:oasis:names:tc:SAML:2.0:protocol";
                case "saml" -> "urn:oasis:names:tc:SAML:2.0:assertion";
                default -> XMLConstants.NULL_NS_URI;
            };
        }

        @Override
        public String getPrefix(String namespaceURI) {
            return null;
        }

        @Override
        public Iterator<String> getPrefixes(String namespaceURI) {
            return java.util.Collections.emptyIterator();
        }
    }
}
