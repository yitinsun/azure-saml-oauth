package com.yitinsun.registration.config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.core.xml.schema.XSAny;
import org.opensaml.core.xml.schema.XSString;
import org.opensaml.saml.saml2.core.Assertion;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

@Component
public class SamlAuthorityConverter {

    public static final String ENTRA_ROLE_CLAIM =
            "http://schemas.microsoft.com/ws/2008/06/identity/claims/role";

    public Collection<GrantedAuthority> convert(Assertion assertion) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
        authorities.add(FactorGrantedAuthority.fromAuthority(
                FactorGrantedAuthority.SAML_RESPONSE_AUTHORITY));
        assertion.getAttributeStatements().stream()
                .flatMap(statement -> statement.getAttributes().stream())
                .filter(attribute -> ENTRA_ROLE_CLAIM.equals(attribute.getName()))
                .flatMap(attribute -> attribute.getAttributeValues().stream())
                .map(SamlAuthorityConverter::attributeValue)
                .filter("app-admin"::equals)
                .findAny()
                .ifPresent(role -> authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN")));
        return authorities;
    }

    static String attributeValue(XMLObject value) {
        if (value instanceof XSString xsString) {
            return xsString.getValue();
        }
        if (value instanceof XSAny xsAny) {
            return xsAny.getTextContent();
        }
        return value.getDOM() != null ? value.getDOM().getTextContent() : null;
    }
}
