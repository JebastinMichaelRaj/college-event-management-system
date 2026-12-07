package com.college.events.service;

import com.college.events.entity.Event;
import com.college.events.entity.Registration;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Renders the participation certificate as a one-page landscape A4 PDF. */
@Service
public class CertificateService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);
    private static final Color BRAND = new Color(31, 78, 121);

    public String certificateNumber(Registration r) {
        return String.format("CEMS-%04d-%06d", r.getEvent().getId(), r.getId());
    }

    public byte[] generate(Registration registration) {
        Event event = registration.getEvent();
        Rectangle page = PageSize.A4.rotate();
        Document document = new Document(page, 60, 60, 60, 60);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.open();

            PdfContentByte canvas = writer.getDirectContentUnder();
            canvas.setColorStroke(BRAND);
            canvas.setLineWidth(4f);
            canvas.rectangle(24, 24, page.getWidth() - 48, page.getHeight() - 48);
            canvas.stroke();
            canvas.setLineWidth(1f);
            canvas.rectangle(34, 34, page.getWidth() - 68, page.getHeight() - 68);
            canvas.stroke();

            Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 36, BRAND);
            Font sub = FontFactory.getFont(FontFactory.HELVETICA, 14, Color.DARK_GRAY);
            Font name = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 30, Color.BLACK);
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 16, Color.BLACK);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, BRAND);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.GRAY);

            document.add(centered("CERTIFICATE OF PARTICIPATION", title, 20, 18));
            document.add(centered("This certificate is proudly presented to", sub, 0, 14));
            document.add(centered(registration.getStudent().getFullName(), name, 0, 14));
            document.add(centered("for successfully participating in", sub, 0, 8));
            document.add(centered(event.getTitle(), bold, 0, 8));
            document.add(centered("held on " + DATE.format(event.getEventDateTime()) + " at " + event.getVenue(),
                    body, 0, 6));
            document.add(centered("Organized by " + event.getOrganizer().getFullName(), body, 0, 40));
            document.add(centered("Certificate No: " + certificateNumber(registration), small, 0, 2));
            document.add(centered("Issued by the College Event Management System", small, 0, 0));

            document.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Could not generate the certificate", e);
        }
        return out.toByteArray();
    }

    private static Paragraph centered(String text, Font font, float spacingBefore, float spacingAfter) {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        p.setSpacingBefore(spacingBefore);
        p.setSpacingAfter(spacingAfter);
        return p;
    }
}
