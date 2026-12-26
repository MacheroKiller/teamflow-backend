package com.amuryllis.teamflow_backend.mail;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.web.util.HtmlUtils;

/** The same email twice: in plain text, and in the simple HTML that every mail program reads. */
final class MailPage {

  private static final String FONT =
      "font-family:Inter,-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;";
  private static final String MONO =
      "font-family:'JetBrains Mono',ui-monospace,Menlo,Consolas,monospace;";

  private MailPage() {}

  static String text(Mail mail, String webUrl) {
    StringBuilder text = new StringBuilder("TeamFlow\n\n").append(mail.title()).append("\n\n");
    mail.before().forEach(line -> text.append(line).append("\n\n"));
    if (mail.code() != null) {
      text.append("    ").append(mail.code()).append("\n\n");
    }
    mail.after().forEach(line -> text.append(line).append("\n\n"));
    if (mail.button() != null) {
      text.append(mail.button().text()).append(": ");
      text.append(webUrl).append(mail.button().path()).append("\n\n");
    }
    return text.append("--\nTeamFlow, ").append(webUrl).append("\n").toString();
  }

  /**
   * The colours are inline because many programs drop the style sheet. The ones that read it also
   * use the dark ones; the rest invert the light ones on their own, which keeps their contrast.
   */
  static String html(Mail mail, String webUrl) {
    String code =
        mail.code() == null
            ? ""
            : """
              <tr><td style="padding:8px 0 24px">
              <div class="code" style="%spadding:16px;border:1px solid #c4c7d4;border-radius:4px;\
              background:#eef1fb;color:#1a1b21;font-size:32px;font-weight:500;letter-spacing:8px;\
              text-align:center">%s</div>
              </td></tr>
              """
                .formatted(MONO, mail.code());
    String button =
        mail.button() == null
            ? ""
            : """
              <tr><td style="padding:8px 0 24px">
              <a class="button" href="%s" style="%sdisplay:inline-block;padding:12px 20px;\
              border-radius:4px;background:#3a5fcd;color:#ffffff;font-size:16px;font-weight:600;\
              text-decoration:none">%s</a>
              </td></tr>
              """
                .formatted(
                    HtmlUtils.htmlEscape(webUrl + mail.button().path()),
                    FONT,
                    HtmlUtils.htmlEscape(mail.button().text()));
    return """
        <!doctype html>
        <html lang="en">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta name="color-scheme" content="light dark">
        <meta name="supported-color-schemes" content="light dark">
        <title>%1$s</title>
        <style>
        :root { color-scheme: light dark; }
        @media (prefers-color-scheme: dark) {
          .page { background: #111318 !important; }
          .card { background: #1e1f25 !important; border-color: #44464f !important; }
          .title, .text { color: #e3e2e9 !important; }
          .brand { color: #7aa2f7 !important; }
          .quiet { color: #c5c6d0 !important; }
          .code { background: #111318 !important; border-color: #8f909a !important; color: #e3e2e9 !important; }
          .button { background: #7aa2f7 !important; color: #111318 !important; }
        }
        </style>
        </head>
        <body class="page" style="margin:0;padding:0;background:#f4f5fb">
        <table class="page" role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#f4f5fb">
        <tr><td align="center" style="padding:24px 12px">
        <table class="card" role="presentation" width="100%%" cellpadding="0" cellspacing="0" \
        style="max-width:480px;border:1px solid #c4c7d4;border-radius:4px;background:#ffffff;text-align:left">
        <tr><td style="padding:24px">
        <table role="presentation" width="100%%" cellpadding="0" cellspacing="0">
        <tr><td class="brand" style="%2$spadding-bottom:20px;color:#3a5fcd;font-size:16px;font-weight:700;letter-spacing:1px">TEAMFLOW</td></tr>
        <tr><td><h1 class="title" style="%2$smargin:0 0 16px;color:#1a1b21;font-size:22px;line-height:1.3">%1$s</h1></td></tr>
        %3$s%4$s%5$s%6$s</table>
        </td></tr>
        </table>
        </td></tr>
        </table>
        </body>
        </html>
        """
        .formatted(
            HtmlUtils.htmlEscape(mail.title()),
            FONT,
            lines(mail.before(), "text", "#1a1b21"),
            code,
            lines(mail.after(), "quiet", "#44464f"),
            button);
  }

  private static String lines(List<String> lines, String name, String color) {
    return lines.stream()
        .map(
            line ->
                "<tr><td class=\"%s\" style=\"%spadding-bottom:16px;color:%s;font-size:16px;line-height:1.5\">%s</td></tr>\n"
                    .formatted(name, FONT, color, HtmlUtils.htmlEscape(line)))
        .collect(Collectors.joining());
  }
}
