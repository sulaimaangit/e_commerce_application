package com.example.auth_service.mail;

import java.util.List;
import java.util.regex.Pattern;

/**
 * The five e-mails, each as HTML (table layout and inline styles, which mail clients need) plus a plain-text twin.
 * Every user-supplied value is HTML-escaped. RigForge colours: green #275b43 on a light paper background.
 */
public final class MailTemplates {
    private static final String BRAND = "#275b43";
    private static final String INK = "#20251f";
    private static final String MUTED = "#687168";
    private static final Pattern FIRST_NAME = Pattern.compile("[\\p{L}\\p{M}\\p{Nd}.'\u2019-]{1,40}");
    private static final Pattern LINK_LIKE = Pattern.compile("\\.[\\p{L}\\p{Nd}-]{2,}");

    private MailTemplates() { }

    /** A rendered mail body. */
    public record Rendered(String subject, String html, String text) { }

    public static Rendered verifyEmail(String name, String link) {
        return render("Verify your email for RigForge",
                "Verify your email address",
                List.of("Hi " + firstName(name) + ",",
                        "Welcome to RigForge! Confirm that this is your email address so you can place orders. "
                                + "The link works once and expires in 24 hours."),
                "Verify my email", link,
                "If you didn't create a RigForge account, you can ignore this email.");
    }

    public static Rendered resetPassword(String name, String link) {
        return render("Reset your RigForge password",
                "Reset your password",
                List.of("Hi " + firstName(name) + ",",
                        "We received a request to reset the password for your RigForge account. Use the button below "
                                + "to choose a new one. The link works once and expires in 30 minutes."),
                "Choose a new password", link,
                "If you didn't ask for this, you can ignore this email. Your password won't change.");
    }

    public static Rendered passwordChanged(String name) {
        return render("Your RigForge password was changed",
                "Your password was changed",
                List.of("Hi " + firstName(name) + ",",
                        "The password for your RigForge account was just changed, and you were signed out of your "
                                + "other devices."),
                null, null,
                "If this wasn't you, reset your password straight away from the sign-in page using \"Forgot "
                        + "password?\", and contact us.");
    }

    public static Rendered confirmNewEmail(String name, String link) {
        return render("Confirm your new RigForge email",
                "Confirm your new email address",
                List.of("Hi " + firstName(name) + ",",
                        "Someone asked to use this address as the sign-in email for a RigForge account. Confirm it "
                                + "with the button below. Until you do, nothing changes. The link works once and "
                                + "expires in 24 hours."),
                "Confirm this email address", link,
                "If you didn't request this, ignore this email and the account will keep its current address.");
    }

    public static Rendered emailChangeRequested(String name, String newEmail) {
        return render("A change to your RigForge email was requested",
                "An email change was requested",
                List.of("Hi " + firstName(name) + ",",
                        "A request was made to change the sign-in email of your RigForge account to " + newEmail
                                + ". Nothing has changed yet: the new address has to confirm it first, and this "
                                + "address stays active until it does."),
                null, null,
                "If this wasn't you, change your password now and contact us.");
    }

    // ------------------------------------------------------------------------------------------------ rendering

    private static Rendered render(String subject, String heading, List<String> paragraphs, String buttonLabel,
            String link, String footer) {
        StringBuilder html = new StringBuilder(2048);
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>").append(escape(subject)).append("</title></head>")
                .append("<body style=\"margin:0;padding:0;background:#f4f5f0;\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"background:#f4f5f0;padding:24px 12px;\"><tr><td align=\"center\">")
                .append("<table role=\"presentation\" width=\"560\" cellpadding=\"0\" cellspacing=\"0\" ")
                .append("style=\"max-width:560px;width:100%;background:#ffffff;border-radius:12px;overflow:hidden;")
                .append("font-family:Segoe UI,Helvetica,Arial,sans-serif;color:").append(INK).append(";\">")
                .append("<tr><td style=\"background:").append(BRAND).append(";padding:18px 28px;color:#ffffff;")
                .append("font-size:22px;font-weight:800;letter-spacing:-0.5px;\">RigForge</td></tr>")
                .append("<tr><td style=\"padding:28px;\">")
                .append("<h1 style=\"margin:0 0 16px;font-size:22px;line-height:1.3;\">").append(escape(heading))
                .append("</h1>");
        for (String paragraph : paragraphs) {
            html.append("<p style=\"margin:0 0 14px;font-size:15px;line-height:1.6;\">").append(escape(paragraph))
                    .append("</p>");
        }
        if (link != null) {
            html.append("<p style=\"margin:22px 0;\"><a href=\"").append(escapeAttribute(link))
                    .append("\" style=\"display:inline-block;background:").append(BRAND)
                    .append(";color:#ffffff;text-decoration:none;font-weight:700;font-size:15px;")
                    .append("padding:12px 22px;border-radius:8px;\">").append(escape(buttonLabel)).append("</a></p>")
                    .append("<p style=\"margin:0 0 14px;font-size:13px;line-height:1.5;color:").append(MUTED)
                    .append(";\">Button not working? Copy this link into your browser:<br>")
                    .append("<a href=\"").append(escapeAttribute(link)).append("\" style=\"color:").append(BRAND)
                    .append(";word-break:break-all;\">").append(escape(link)).append("</a></p>");
        }
        html.append("<p style=\"margin:18px 0 0;font-size:13px;line-height:1.5;color:").append(MUTED).append(";\">")
                .append(escape(footer)).append("</p></td></tr>")
                .append("<tr><td style=\"padding:14px 28px;background:#f4f5f0;font-size:12px;color:").append(MUTED)
                .append(";\">RigForge · PC components and equipment. This is an automated message; please don't reply.")
                .append("</td></tr></table></td></tr></table></body></html>");

        StringBuilder text = new StringBuilder(512);
        text.append("RIGFORGE\n\n").append(heading).append("\n\n");
        for (String paragraph : paragraphs) text.append(paragraph).append("\n\n");
        if (link != null) text.append(buttonLabel).append(":\n").append(link).append("\n\n");
        text.append(footer).append("\n\n--\nRigForge · PC components and equipment\n");
        return new Rendered(subject, html.toString(), text.toString());
    }

    /**
     * The greeting. Anyone can register someone else's address under any "name", and this text then reaches that
     * person's inbox from us, so only something that reads as a name is repeated: letters, with . ' and - between
     * them, and nothing a mail client would turn into a link ("evil.com").
     */
    private static String firstName(String name) {
        String first = name == null ? "" : name.trim().split("\\s", 2)[0];
        return FIRST_NAME.matcher(first).matches() && !LINK_LIKE.matcher(first).find() ? first : "there";
    }

    static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String escapeAttribute(String value) {
        return escape(value);
    }
}
