package net.security.infosec.utils;

import net.security.infosec.models.dto.CertificateInfo;

import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;
import javax.security.auth.x500.X500Principal;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public final class CertificateParser {

    private static final String OID_SNILS = "1.2.643.3.131.1.1";
    private static final String OID_OGRN = "1.2.643.100.3";
    private static final String OID_EMAIL = "1.2.840.113549.1.9.1";
    private static final String OID_SURNAME = "2.5.4.4";
    private static final String OID_GIVENNAME = "2.5.4.42";

    private CertificateParser() {
    }

    public static CertificateInfo parse(byte[] certBytes) {
        try {
            X509Certificate cert = readCertificate(certBytes);
            Map<String, String> attributes = parseSubject(cert);

            CertificateInfo info = new CertificateInfo();
            info.setFullName(attributes.get("CN"));
            info.setSurname(attr(attributes, "SURNAME", OID_SURNAME));
            info.setGivenName(attr(attributes, "GIVENNAME", OID_GIVENNAME));
            info.setEmail(attr(attributes, OID_EMAIL, "EMAILADDRESS", "E"));
            info.setSnils(attributes.get(OID_SNILS));
            info.setOgrn(attributes.get(OID_OGRN));
            info.setOrganization(attributes.get("O"));
            info.setPosition(attributes.get("T"));
            info.setRegion(attributes.get("ST"));
            info.setCountry(attributes.get("C"));
            info.setSubject(cert.getSubjectX500Principal().getName());
            info.setIssuer(cert.getIssuerX500Principal().getName());
            info.setSerialNumber(cert.getSerialNumber().toString(16));
            info.setIssueDate(toLocalDate(cert.getNotBefore()));
            info.setExpirationDate(toLocalDate(cert.getNotAfter()));
            return info;
        } catch (Exception e) {
            throw new RuntimeException("Не удалось разобрать сертификат: " + e.getMessage(), e);
        }
    }

    private static X509Certificate readCertificate(byte[] bytes) throws Exception {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        byte[] der = isDer(bytes) ? bytes : pemToDer(bytes);
        return (X509Certificate) factory.generateCertificate(new ByteArrayInputStream(der));
    }

    private static boolean isDer(byte[] bytes) {
        return bytes.length > 0 && (bytes[0] & 0xFF) == 0x30;
    }

    private static byte[] pemToDer(byte[] pem) {
        String text = new String(pem, StandardCharsets.US_ASCII);
        String base64 = text
                .replace("-----BEGIN CERTIFICATE-----", "")
                .replace("-----END CERTIFICATE-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(base64);
    }

    private static Map<String, String> parseSubject(X509Certificate cert) throws Exception {
        Map<String, String> attributes = new HashMap<>();
        String dn = cert.getSubjectX500Principal().getName(X500Principal.RFC2253);
        LdapName ldapName = new LdapName(dn);
        for (Rdn rdn : ldapName.getRdns()) {
            String type = rdn.getType().toUpperCase();
            attributes.put(type, decodeValue(rdn.getValue()));
        }
        return attributes;
    }

    private static String decodeValue(Object value) {
        if (value instanceof byte[] bytes) {
            return decodeDer(bytes);
        }
        return String.valueOf(value);
    }

    private static String decodeDer(byte[] der) {
        if (der.length < 2) {
            return "";
        }
        int length = der[1] & 0xFF;
        int contentStart = 2;
        int contentLength = Math.min(length, der.length - contentStart);
        return new String(der, contentStart, contentLength, StandardCharsets.US_ASCII);
    }

    private static String attr(Map<String, String> attributes, String... keys) {
        for (String key : keys) {
            String value = attributes.get(key.toUpperCase());
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static LocalDate toLocalDate(java.util.Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
