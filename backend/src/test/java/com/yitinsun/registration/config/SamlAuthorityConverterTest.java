package com.yitinsun.registration.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.opensaml.core.config.InitializationService;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.schema.XSString;
import org.opensaml.core.xml.schema.impl.XSStringBuilder;
import org.opensaml.saml.common.SAMLObjectBuilder;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Attribute;
import org.opensaml.saml.saml2.core.AttributeStatement;
import org.opensaml.saml.saml2.core.AttributeValue;
import org.springframework.security.core.GrantedAuthority;

class SamlAuthorityConverterTest {

    private final SamlAuthorityConverter converter = new SamlAuthorityConverter();

    @BeforeAll
    static void initOpenSaml() throws Exception {
        InitializationService.initialize();
    }

    @Test
    void assertionWithoutRoleGetsUserAndSamlFactor() {
        Collection<GrantedAuthority> authorities = converter.convert(assertion(null));
        assertTrue(has(authorities, "ROLE_USER"));
        assertTrue(has(authorities, "FACTOR_SAML_RESPONSE"));
        assertFalse(has(authorities, "ROLE_ADMIN"));
    }

    @Test
    void appAdminRoleAddsAdmin() {
        Collection<GrantedAuthority> authorities = converter.convert(assertion("app-admin"));
        assertTrue(has(authorities, "ROLE_ADMIN"));
        assertTrue(has(authorities, "ROLE_USER"));
        assertTrue(has(authorities, "FACTOR_SAML_RESPONSE"));
    }

    @Test
    void appUserRoleDoesNotAddAdmin() {
        Collection<GrantedAuthority> authorities = converter.convert(assertion("app-user"));
        assertFalse(has(authorities, "ROLE_ADMIN"));
        assertTrue(has(authorities, "ROLE_USER"));
    }

    private static boolean has(Collection<GrantedAuthority> authorities, String value) {
        return authorities.stream().anyMatch(authority -> value.equals(authority.getAuthority()));
    }

    @SuppressWarnings("unchecked")
    private static Assertion assertion(String role) {
        var builders = XMLObjectProviderRegistrySupport.getBuilderFactory();
        Assertion assertion = ((SAMLObjectBuilder<Assertion>) builders.getBuilder(Assertion.DEFAULT_ELEMENT_NAME))
                .buildObject();
        if (role == null) {
            return assertion;
        }
        AttributeStatement statement = ((SAMLObjectBuilder<AttributeStatement>) builders
                .getBuilder(AttributeStatement.DEFAULT_ELEMENT_NAME)).buildObject();
        Attribute attribute = ((SAMLObjectBuilder<Attribute>) builders.getBuilder(Attribute.DEFAULT_ELEMENT_NAME))
                .buildObject();
        attribute.setName(SamlAuthorityConverter.ENTRA_ROLE_CLAIM);
        XSString value = ((XSStringBuilder) builders.getBuilder(XSString.TYPE_NAME))
                .buildObject(AttributeValue.DEFAULT_ELEMENT_NAME, XSString.TYPE_NAME);
        value.setValue(role);
        attribute.getAttributeValues().add(value);
        statement.getAttributes().add(attribute);
        assertion.getAttributeStatements().add(statement);
        return assertion;
    }
}
