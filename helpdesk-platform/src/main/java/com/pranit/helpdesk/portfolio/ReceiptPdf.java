package com.pranit.helpdesk.portfolio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

public final class ReceiptPdf {
  private ReceiptPdf() {}

  public static byte[] validate(MultipartFile file) throws IOException {
    var invalid =
        new ResponseStatusException(
            HttpStatus.BAD_REQUEST, "Choose an unencrypted PDF under 4 MB.");
    if (file.isEmpty()
        || file.getSize() >= 4_000_000
        || !"application/pdf".equals(file.getContentType())
        || file.getOriginalFilename() == null
        || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".pdf")) throw invalid;
    byte[] bytes = file.getBytes();
    String raw = new String(bytes, StandardCharsets.ISO_8859_1);
    if (!raw.startsWith("%PDF-") || !raw.stripTrailing().endsWith("%%EOF")) throw invalid;
    try (var doc = Loader.loadPDF(bytes)) {
      var catalog = doc.getDocumentCatalog();
      if (doc.isEncrypted()
          || doc.getNumberOfPages() < 1
          || doc.getNumberOfPages() > 10
          || catalog.getOpenAction() != null
          || catalog.getAcroForm() != null
          || (catalog.getNames() != null
              && (catalog.getNames().getJavaScript() != null
                  || catalog.getNames().getEmbeddedFiles() != null))) throw invalid;
    } catch (IOException | IllegalArgumentException e) {
      throw invalid;
    }
    return bytes;
  }

  public static byte[] generate(TicketPayments.Charge charge, String customer) throws IOException {
    if (charge.paidAt() == null)
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment pending.");
    try (var doc = new PDDocument();
        var output = new ByteArrayOutputStream()) {
      var page = new PDPage();
      doc.addPage(page);
      var regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
      var bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
      try (var canvas = new PDPageContentStream(doc, page)) {
        canvas.setNonStrokingColor(0.25f, 0.21f, 0.65f);
        canvas.addRect(0, 650, 612, 142);
        canvas.fill();
        canvas.beginText();
        canvas.setNonStrokingColor(1f);
        canvas.setFont(bold, 23);
        canvas.newLineAtOffset(45, 716);
        canvas.showText("HelpDesk   /   Payment receipt");
        canvas.setFont(regular, 12);
        canvas.newLineAtOffset(0, -30);
        canvas.showText("SIMULATED PAYMENT     |     No money transferred");
        canvas.setNonStrokingColor(0.12f, 0.15f, 0.27f);
        canvas.setFont(bold, 24);
        canvas.newLineAtOffset(0, -108);
        canvas.showText("INR " + charge.amount() + "    Paid");
        canvas.setFont(regular, 13);
        for (String line :
            List.of(
                customer,
                "Ticket #" + charge.ticketId(),
                charge.reason(),
                "Method: " + charge.method(),
                "Paid at: " + charge.paidAt(),
                "Reference: " + charge.reference())) {
          String remaining = line.replaceAll("[^ -~]", "?");
          int spacing = 39;
          while (!remaining.isEmpty()) {
            int end = remaining.length();
            while (regular.getStringWidth(remaining.substring(0, end)) * 0.013 > 510) end--;
            if (end < remaining.length() && remaining.lastIndexOf(' ', end) > 0) {
              end = remaining.lastIndexOf(' ', end);
            }
            canvas.newLineAtOffset(0, -spacing);
            canvas.showText(remaining.substring(0, end));
            remaining = remaining.substring(end).stripLeading();
            spacing = 18;
          }
        }
        canvas.endText();
      }
      doc.save(output);
      return output.toByteArray();
    }
  }
}
