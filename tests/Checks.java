import java.nio.charset.StandardCharsets;
import java.util.zip.ZipInputStream;
import java.io.ByteArrayInputStream;
class Checks {
    static int n;
    static void check(boolean pass){if(!pass)throw new AssertionError("Check "+(n+1));n++;}
    static void field(String s,String k,String v){check(Invoices.parse(s).contains("\""+k+"\":\""+v+"\""));}
    public static void main(String[] args) throws Exception{
        field("North Trade TAX INVOICE\nBengaluru","vendor","North Trade");
        field("S ubtota| 12,000.00","subtotal","12000.00");
        field("Invoice Date: 18/1 2/2026","date","2026-12-18");
        field("nnn nee\nMaple Office Supplies TAX INVOICE\nBengaluru","vendor","Maple Office Supplies");
        field("TAX INVOICE\nRiver Textiles","vendor","River Textiles");
        field("Cedarline Print Co.\nPrint and packaging\nSAMPLE INVOICE","vendor","Cedarline Print Co.");
        field("SAMPLE INVOICE\nElm Stationery","vendor","Elm Stationery");
        field("EXAMPLE TAX INVOICE","vendor","");
        field("Juniper Print SAMPLE INVOICE","vendor","Juniper Print");
        field("DEMO INVOICE\nVendor: Sample Works","vendor","Sample Works");
        field("Commercial Invoice\nGlade Print Co.","vendor","Glade Print Co.");
        String text="ACME Traders\nInvoice No: T-882\nInvoice Date: 14/12/2026\nSubtotal INR 1,00,000.00\nCGST 9% 9,000\nSGST 9% 9,000\nGrand Total ₹1,18,000.00";
        field(text,"vendor","ACME Traders");field(text,"number","T-882");field(text,"date","2026-12-14");
        field(text,"subtotal","100000.00");field(text,"tax","18000.00");field(text,"total","118000.00");field(text,"currency","INR");
        field("Invoice Date: 31/02/2025","date","");field("Date 29 Feb 2024","date","2024-02-29");field("Invoice date 2025-07-02","date","2025-07-02");
        field("Bill No. 0009","number","0009");field("GSTIN: 29ABCDE1234F1Z5","gst","29ABCDE1234F1Z5");
        field("Total $1,234.50","total","1234.50");field("Due date 12/10/2025","date","");
        field("Total 23,4.50","total","");field("Subtotal 40.00","total","");field("Vendor: Abc & Co","vendor","Abc & Co");
        field("Invoice #Q-102","number","Q-102");field("VAT: 20.00","tax","20.00");
        try{Invoices.parse("  ");check(false);}catch(IllegalArgumentException e){check(true);}
        try{Workbook.write("invalid");check(false);}catch(IllegalArgumentException e){check(true);}
        byte[] x=Workbook.write("%3D2%2B2\t007\t2026-07-19\tINR\t\t30\t5\t35\tx.pdf");
        int entries=0;
        try(var zip=new ZipInputStream(new ByteArrayInputStream(x))){
            for(var e=zip.getNextEntry();e!=null;e=zip.getNextEntry()){
                entries++;String xml=new String(zip.readAllBytes(),StandardCharsets.UTF_8);
                if(e.getName().endsWith("sheet1.xml"))check(!xml.contains("<f>")&&xml.contains("=2+2")&&xml.contains("<v>35</v>"));
            }
        }
        check(entries==6);System.out.println(n+" Java checks passed.");
    }
}
