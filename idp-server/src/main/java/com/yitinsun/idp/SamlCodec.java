package com.yitinsun.idp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.LogoutRequest;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

public final class SamlCodec {

    private SamlCodec() {}

    public static AuthnRequest parseAuthnRequest(String encoded, boolean redirectBinding) throws Exception {
        return (AuthnRequest) unmarshall(decode(encoded, redirectBinding));
    }

    public static LogoutRequest parseLogoutRequest(String encoded, boolean redirectBinding) throws Exception {
        return (LogoutRequest) unmarshall(decode(encoded, redirectBinding));
    }

    private static byte[] decode(String encoded, boolean redirectBinding) throws Exception {
        byte[] raw = Base64.getDecoder().decode(encoded);
        if (!redirectBinding) {
            return raw;
        }
        try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(raw), new Inflater(true));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            in.transferTo(out);
            return out.toByteArray();
        }
    }

    private static Object unmarshall(byte[] xml) throws Exception {
        Document document = XMLObjectProviderRegistrySupport.getParserPool()
                .parse(new ByteArrayInputStream(xml));
        Element element = document.getDocumentElement();
        Unmarshaller unmarshaller = XMLObjectProviderRegistrySupport.getUnmarshallerFactory()
                .getUnmarshaller(element);
        return unmarshaller.unmarshall(element);
    }

    public static String pemBody(String pem, String label) {
        return pem.replace("-----BEGIN " + label + "-----", "")
                .replace("-----END " + label + "-----", "")
                .replaceAll("\\s+", "");
    }

    public static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    public static String utf8(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
