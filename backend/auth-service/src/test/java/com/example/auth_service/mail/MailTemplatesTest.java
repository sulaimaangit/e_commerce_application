package com.example.auth_service.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MailTemplatesTest {
    private static final String LINK = "https://shop.test/auth/verify-email?token=abc_DEF-123";

    @Test
    void everyMailHasHtmlAndPlainTextWithRigForgeBranding() {
        var all = new MailTemplates.Rendered[] {
                MailTemplates.verifyEmail("Asha Rao", LINK),
                MailTemplates.resetPassword("Asha Rao", LINK),
                MailTemplates.passwordChanged("Asha Rao"),
                MailTemplates.confirmNewEmail("Asha Rao", LINK),
                MailTemplates.emailChangeRequested("Asha Rao", "new@example.com")};
        for (var mail : all) {
            assertThat(mail.subject()).isNotBlank();
            assertThat(mail.html()).startsWith("<!DOCTYPE html>").contains("RigForge").contains("#275b43").contains("Hi Asha,");
            assertThat(mail.text()).contains("RIGFORGE").contains("Hi Asha,").doesNotContain("<");
        }
    }

    @Test
    void linksAppearAsAButtonAndAsPlainText() {
        var mail = MailTemplates.verifyEmail("Asha", LINK);
        assertThat(mail.html()).contains("href=\"" + LINK + "\"");
        assertThat(mail.text()).contains(LINK);
        assertThat(MailTemplates.passwordChanged("Asha").html()).doesNotContain("href="); // notices carry no link
        assertThat(MailTemplates.passwordChanged("Asha").text()).doesNotContain("token=");
    }

    @Test
    void validityPeriodsAreStated() {
        assertThat(MailTemplates.verifyEmail("A", LINK).text()).contains("24 hours");
        assertThat(MailTemplates.resetPassword("A", LINK).text()).contains("30 minutes");
        assertThat(MailTemplates.confirmNewEmail("A", LINK).text()).contains("24 hours");
    }

    @Test
    void userSuppliedTextIsEscapedInHtml() {
        var mail = MailTemplates.verifyEmail("<script>alert(1)</script> \"Bob\"", LINK);
        assertThat(mail.html()).doesNotContain("<script>").doesNotContain("alert(1)").contains("Hi there,");
        var changed = MailTemplates.emailChangeRequested("Asha", "x@y.com\"><img src=x>");
        assertThat(changed.html()).doesNotContain("<img src=x>");
    }

    @Test
    void aNameThatIsReallyAMessageOrALinkIsNotRepeatedToTheRecipient() {
        // anyone can register someone else's address, so the "name" must not become text we deliver for them
        for (String name : new String[] {"evil.com", "https://evil.example/win", "www.evil.com Claim", "a@b.co", "You<b>won</b>"}) {
            var mail = MailTemplates.verifyEmail(name, LINK);
            assertThat(mail.text()).as(name).contains("Hi there,").doesNotContain("evil").doesNotContain("won");
            assertThat(mail.html()).as(name).contains("Hi there,").doesNotContain("evil").doesNotContain("won");
        }
        for (String name : new String[] {"Asha", "J.R. Smith", "O'Neil", "Anne-Marie", "\u0906\u0936\u093e"}) {
            assertThat(MailTemplates.verifyEmail(name, LINK).text()).as(name).contains("Hi " + name.split(" ")[0] + ",");
        }
    }

    @Test
    void aMissingNameFallsBackToThere() {
        assertThat(MailTemplates.resetPassword("  ", LINK).text()).contains("Hi there,");
        assertThat(MailTemplates.resetPassword(null, LINK).text()).contains("Hi there,");
    }
}
