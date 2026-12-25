import com.sun.net.httpserver.*;
import java.awt.Desktop;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Single-user local server. Only text ever crosses the browser/Java boundary. */
public class Folio {
    static final Path ROOT = Path.of("web").toAbsolutePath().normalize();
    static final int PORT = Integer.getInteger("folio.port", 8792);
    static final String ADDRESS = "127.0.0.1:" + PORT, ORIGIN = "http://" + ADDRESS;
    static final Map<String,String> TYPES = Map.of("html","text/html; charset=utf-8","css","text/css","js","text/javascript",
            "mjs","text/javascript","wasm","application/wasm","pdf","application/pdf","ttf","font/ttf","png","image/png","svg","image/svg+xml");
    public static void main(String[] args) throws Exception {
        if (!Files.isRegularFile(ROOT.resolve("index.html"))) throw new IOException("Open the extracted Folio project folder first.");
        HttpServer server;
        try { server = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 16); }
        catch (BindException e) { throw new IOException("Port in use. Stop the earlier Folio session first or use java -Dfolio.port=8793 -jar Folio.jar"); }
        server.createContext("/",Folio::handle);
        server.setExecutor(new ThreadPoolExecutor(3, 6, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32), new ThreadPoolExecutor.CallerRunsPolicy()));
        server.start();
        System.out.println("Folio is ready at " + ORIGIN + "/   Keep this terminal open. Ctrl+C stops the app.");
        try {
            if (!Boolean.getBoolean("folio.noBrowser") && Desktop.isDesktopSupported())
                Desktop.getDesktop().browse(URI.create(ORIGIN + "/"));
        } catch (Exception ignored) { System.out.println("Open the address above in Chrome or Edge."); }
    }
    static void send(HttpExchange x,int status,String type,byte[] data) throws IOException {
        x.getResponseHeaders().set("Content-Type",type);
        x.sendResponseHeaders(status,data.length);
        x.getResponseBody().write(data);
    }
    static void error(HttpExchange x,int code) throws IOException {
        send(x,code,"text/plain",("Request rejected ("+code+")").getBytes(UTF_8));
    }
    static void handle(HttpExchange x) throws IOException {
        try(x) {
            var h=x.getResponseHeaders();
            h.set("Content-Security-Policy","default-src 'none'; script-src 'self' 'wasm-unsafe-eval'; worker-src 'self'; connect-src 'self' blob:; img-src 'self' data: blob:; style-src 'self'; font-src 'self' blob:; frame-ancestors 'none'; form-action 'none'; base-uri 'none'");
            h.set("X-Content-Type-Options","nosniff");
            h.set("Referrer-Policy","no-referrer");
            h.set("Cross-Origin-Resource-Policy","same-origin");
            h.set("Cache-Control","no-store");
            String path=x.getRequestURI().getPath();
            var req=x.getRequestHeaders();
            String origin=req.getFirst("Origin");
            if (!ADDRESS.equals(req.getFirst("Host")) || (origin!=null && !ORIGIN.equals(origin))) {error(x,403);return;}
            if (path.equals("/extract") || path.equals("/export")) {
                if (!"POST".equals(x.getRequestMethod())) {error(x,405);return;}
                if (!ORIGIN.equals(origin)||!"1".equals(req.getFirst("X-Folio"))) {error(x,403);return;}
                int max=path.equals("/export")?8_000_000:600_000;
                byte[] bytes=x.getRequestBody().readNBytes(max+1);
                if(bytes.length>max){error(x,413);return;}
                String body=new String(bytes,UTF_8);
                try {
                    if(path.equals("/extract")) send(x,200,"application/json",Invoices.parse(body).getBytes(UTF_8));
                    else send(x,200,"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",Workbook.write(body));
                } catch(IllegalArgumentException ex){error(x,400);}
                return;
            }
            if (!x.getRequestMethod().equals("GET")) {error(x,405);return;}
            if (path.equals("/")) path="/index.html";
            if(!path.matches("/[a-zA-Z0-9._/-]+") || path.contains("..")) {error(x,404);return;}
            Path p=ROOT.resolve(path.substring(1)).normalize();
            if(!p.startsWith(ROOT)||!Files.isRegularFile(p)||!p.toRealPath().startsWith(ROOT.toRealPath())){error(x,404);return;}
            h.set("Content-Type",TYPES.getOrDefault(path.substring(path.lastIndexOf('.')+1),"application/octet-stream"));
            x.sendResponseHeaders(200,Files.size(p));
            Files.copy(p,x.getResponseBody());
        }
    }
}
