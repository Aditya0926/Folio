import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.*;

/** Suggestions only. Unreadable or missing fields are left for the operator. */
final class Invoices {
    static String first(String s,String regex) {
        Matcher m=Pattern.compile(regex,Pattern.CASE_INSENSITIVE | Pattern.MULTILINE).matcher(s);
        return m.find()?m.group(1).strip():"";
    }
    static String date(String raw) {
        String clean=raw.replaceAll("(?i)(\\d)(st|nd|rd|th)\\b","$1").replaceAll("[ ,./-]+","-");
        for(String format:List.of("uuuu-M-d","d-M-uuuu","d-MMM-uuuu","d-MMMM-uuuu","MMM-d-uuuu","MMMM-d-uuuu","d-M-uu")) {
            try {
                var fmt=new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(format)
                    .toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
                LocalDate date=LocalDate.parse(clean,fmt);
                if(date.getYear()>=1900 && date.getYear()<=9999) return date.toString();
            } catch(DateTimeException ignore){}
        }
        return "";
    }
    static final String PRICE="(?:INR|Rs\\.?|USD|GBP|EUR|₹|\\$|€|£)? *([0-9][0-9,]*(?:\\.[0-9]{1,2})?) *(?:INR|USD|GBP|EUR|₹)?$";
    static String money(String s,String label) {
        String value=first(s,"^ *(?:"+label+")\\b *(?:\\(?@? *\\d{1,2}(?:\\.\\d+)? *%\\)?)? *(?:[:=]|- )? *"+PRICE);
        if(!value.matches("(?:\\d+|\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})+,\\d{3})(?:\\.\\d{1,2})?"))return "";
        return new BigDecimal(value.replace(",","")).setScale(2).toPlainString();
    }
    static String quote(String v) {
        return "\""+v.replace("\\","\\\\").replace("\"","\\\"").replaceAll("\\p{Cntrl}"," ")+"\"";
    }
    static boolean plausibleName(String name) {
        return name.length()>2 && name.length()<110 && name.matches(".*\\p{L}.*")
            && !name.matches("(?i).*(?:invoice|receipt|\\bdate\\b|gstin|\\btax\\b|bill to|ship to|@|^phone|^page |^estimate|^total|^due|^customer|^bill no|^subtotal|^amount|^order|^balance|^bill of supply$).*");
    }
    static String parse(String text) {
        String s=Normalizer.normalize(text,Normalizer.Form.NFKC).replace("\r","\n")
            .replaceAll("[\\p{Zs}\\t]+"," ").replaceAll("(?m)^ +| +$","").strip();
        if(s.isEmpty() || s.lines().anyMatch(line->line.length()>10000))throw new IllegalArgumentException();
        // Common OCR splits in dates and letter/vertical-bar swaps in labels.
        s=s.replaceAll("(?im)^s *ub *tota[l1i|](?= |:)","Subtotal")
           .replaceAll("([0-9][./-])([0-9]) ([0-9])([./-][0-9])","$1$2$3$4");
        String vendor=first(s,"^(?:vendor|supplier|seller|sold by|billed by|issued by|from)(?: name)? *[:\\-] *(.{2,110})$");
        // Strip document headings before considering letterhead candidates.
        // A standalone heading (e.g. SAMPLE INVOICE) is never a supplier.
        String heading = "(?i)(?:^| +)(?:(?:tax|sales|commercial|pro[ -]?forma|original|copy|duplicate|retail|cash|purchase|sample|demo|test|draft|specimen|example|vat|gst|final|paid) +)*invoice$";
        List<String> top=s.lines().filter(l->!l.isBlank()).limit(6).toList();
        if(vendor.isEmpty()) {
            for(String l:top) {
                String candidate=l.replaceFirst(heading,"").strip();
                if(!candidate.equals(l) && plausibleName(candidate)) {vendor=candidate;break;}
            }
        }
        if(vendor.isEmpty()) vendor=top.stream().filter(Invoices::plausibleName).findFirst().orElse("");
        String number=first(s,"\\b(?:invoice|inv\\.?|bill|receipt) *(?:(?:number|no\\.?|id|ref\\.?) *[:#-]?|[:#]) *([A-Z0-9][A-Z0-9._/-]{0,58})");
        if(number.isEmpty()) number=first(s,"^(?:tax )?invoice +((?=[A-Z0-9/_-]*\\d)[A-Z0-9/_-]{2,50})$");
        if(number.matches("(?i)date|number|no|due|amount|total"))number="";
        String dt="(\\d{4}[-./]\\d{1,2}[-./]\\d{1,2}|\\d{1,2}(?:st|nd|rd|th)?[ .\\-/]+(?:\\d{1,2}|[A-Za-z]{3,9})[ ,./-]+(?:\\d{4}|\\d{2})|[A-Za-z]{3,9} +\\d{1,2},? +\\d{4})\\b";
        String raw=first(s,"\\b(?:invoice date|date of issue|bill date|date issued|issued on) *[:\\-]? *"+dt);
        if(raw.isEmpty())raw=first(s,"^date *[:\\-]? *"+dt);
        String currency=first(s,"(₹|\\$|£|€|\\b(?:INR|Rs\\.?|USD|GBP|EUR)\\b)").toUpperCase(Locale.ROOT);
        currency=switch(currency){case "₹","RS","RS."->"INR";case "$"->"USD";case "£"->"GBP";case "€"->"EUR";default->currency;};
        String sub=money(s,"sub[ -]?total|taxable (?:value|amount)|net amount before tax|amount before tax|total before tax");
        String tax=money(s,"total (?:tax|gst)(?: amount)?|tax(?: amount)?|sales tax|gst|igst|vat");
        String c=money(s,"cgst"),g=money(s,"sgst|utgst");
        if(tax.isEmpty()&&!c.isEmpty()&&!g.isEmpty()) tax=new BigDecimal(c).add(new BigDecimal(g)).toPlainString();
        String total=money(s,"grand total|invoice total|total payable|total invoice value|total amount(?: due| payable)?|net payable|invoice amount");
        if(total.isEmpty())total=money(s,"total|amount payable|amount due|balance due");
        String gst=first(s,"\\bGSTIN(?:/UIN)? *[:\\-]? *([0-9]{2}[a-z0-9]{13})\\b").toUpperCase(Locale.ROOT);
        String[] keys={"vendor","number","date","currency","gst","subtotal","tax","total"};
        String[] values={vendor,number,date(raw),currency,gst,sub,tax,total};
        StringJoiner out=new StringJoiner(",","{","}");
        for(int i=0;i<keys.length;i++)out.add(quote(keys[i])+":"+quote(values[i]));
        return out.toString();
    }
}
