# Folio | Invoice desk

Folio helps a bookkeeper convert one supplier invoice at a time into an Excel register. The original stays in the browser. A Java process on your machine receives text for field extraction and reviewed data for export. The browser uses a local English Tesseract neural network for scans. The Java rules suggest fields, so always check the results.

## First run

1. Extract the entire ZIP. In VS Code open the Folio folder containing Folio.jar and web.
2. In Terminal → New Terminal run `java -jar Folio.jar` with Java 21 or newer. You can also use Ctrl + Shift + B in the project.
3. Open [Folio](http://127.0.0.1:8792/) in a current Chrome or Edge window if it does not open automatically. Leave the terminal running. Use Ctrl + C there to stop.
4. Click **Sample PDF**. Check Studio North, SN-1042, 18 December 2026, INR 12,000 subtotal, 2,160 tax and 14,160 total. Tick the review box and save.
5. Choose **New invoice → Scanned invoice** for a local OCR example. Verify Maple Office Supplies and MS-2045 against the preview. This is a second fictional invoice.
6. Use **Saved invoices → Export Excel**. Clear the search first for a full export. Delete both sample records before recording your own invoices.

## Working limits

- One invoice per PDF, PNG or JPEG. Up to five pages, 10 MiB and 32 megapixels per image. Export at most 5,000 matching invoices per file. No paid API, Maven, Gmail or Python setup needed.
- Numeric source dates are interpreted day first or ISO year first. Dollar symbols suggest USD. Supported currencies are INR, USD, EUR and GBP. Amounts are nonnegative with up to two decimal places. Enter corrections without thousands separators.
- The app suggests a supplier name, reference, date, GSTIN if present, currency, subtotal, tax and total. Look at **Extracted text** if a suggestion looks wrong. Numeric OCR errors, mixed text and scanned PDFs, faint pages and unfamiliar layouts can produce wrong suggestions. Blank optional values are allowed. The arithmetic check is advisory because shipping, rounding and discounts may apply. Folio does not file taxes, certify GSTINs or extract individual line items.
- A repeated vendor and invoice number is blocked after normalizing case and spaces. Edit the existing record if you need to correct it.
- Saved fields and filenames use IndexedDB in the current browser profile at this exact local address. Folio does not encrypt those records or retain the original documents. Keep the originals elsewhere and export backups regularly. Clearing site data, using a private window or changing the port or browser affects access.
- Use a private computer and trusted files. This is a single-user local application. Do not expose it on the public internet. An Excel export is an unencrypted file. No billing or automatic accounting posting is enabled.

## Code and tests

Use a JDK 21 or newer. Stop Folio before rebuilding. Run `java Build.java` to compile, run the tests and create a fresh Folio.jar. Run `java -jar Folio.jar` to launch. For independent QA use another port with `java -Dfolio.port=8793 -jar Folio.jar`.

| Module | Responsibility |
| --- | --- |
| src/Folio.java | Loopback HTTP server, browser launch, request checks and size limits |
| src/Invoices.java | Field matching, date parsing, number grouping and split GST |
| src/Workbook.java | Excel workbook with literal text cells, numeric amounts, frozen header and filters |
| web/reader.js | PDF.js rendering and Tesseract OCR |
| web/app.js and web/db.js | Review, arithmetic, duplicate checks, search, edits, deletion and browser storage |
| tests/Checks.java | Java regression cases |

Libraries bundled for offline use include PDF.js 5.6.205, Tesseract.js and Tesseract.js core 7.0.0, tessdata_fast English, DM Sans and selected Lucide 1.8.0 icons. See licenses and web/lib for attribution and license files.

## Try a different layout in version 1.1

In Workspace select Choose invoice and choose the Cedarline PDF in the examples folder. Check invoice CP-3086, vendor Cedarline Print Co., subtotal INR 8,000, combined tax INR 1,440 and total INR 9,440. This is a fictional test document. The two tax lines are combined in the Tax field. If you upgraded from an earlier Folio version, stop the old server before launching this copy and use the same browser and port for your records.
