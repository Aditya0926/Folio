# Verification notes

Local test environment: Linux, OpenJDK 21, headless Chromium. All documents used were fictional.

- `java Build.java` passed 34 assertions, including field parsing, invalid dates, grouped Indian prices, split GST, missing values, OCR spacing, worksheet structure and formula-like text.
- JavaScript syntax checks passed for app.js, db.js and reader.js.
- Browser checks covered the sample PDF, scanned PNG, JPEG, image-only PDF, multipage navigation and zoom, invalid files, a locked PDF, six-page rejection and cancellation.
- The review flow covered validation, approval, saving, reloading, duplicate blocking, editing, total mismatch warnings, deletion, search and filtered export. Desktop and 375-pixel layouts were checked. Browser test requests stayed local.
- Eight HTTP checks covered missing request headers, a cross-origin request, an oversized text body, a malformed export and restricted file and method access.
- Two generated Excel workbooks were reopened with openpyxl. Row selection and numeric totals were checked. A formula-like vendor name stayed text.
- The samples first exposed errors reading a letterhead, spaced digits and a subtotal label. Regression cases were added after correction. These checks do not measure accuracy on arbitrary customer invoices.

Windows, Microsoft Excel desktop and real client invoices were not tested. Use manual review on every document.

## Version 1.1

An independent invoice with a separate SAMPLE INVOICE label revealed a vendor recognition error. The heading filter now handles common standalone headings and headings on the same line as the supplier. Six regression checks cover this change. A Chromium upload test checked all eight fields, saved the record and exported the sheet. Reopening it with openpyxl verified the vendor, subtotal, combined tax and total. The original browser suite passed again.
