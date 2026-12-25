import javax.tools.ToolProvider;
import java.nio.file.*;
import java.util.jar.*;
class Build {
    public static void main(String[] args) throws Exception {
        Path bin=Files.createTempDirectory("folio-build");
        try{
            var compiler=ToolProvider.getSystemJavaCompiler();
            if(compiler==null)throw new IllegalStateException("Use a JDK 21 or newer.");
            int result=compiler.run(null,null,null,"-source","21","-target","21","-encoding","UTF-8","-Xlint:all","-d",bin.toString(),
                "src/Folio.java","src/Invoices.java","src/Workbook.java","tests/Checks.java");
            if(result!=0)throw new IllegalStateException("Compilation failed.");
            var java=Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java");
            if(new ProcessBuilder(java.toString(),"-cp",bin.toString(),"Checks").inheritIO().start().waitFor()!=0)throw new IllegalStateException("Tests failed.");
            var mf=new Manifest();
            mf.getMainAttributes().putValue("Manifest-Version","1.0");
            mf.getMainAttributes().putValue("Main-Class","Folio");
            try(var out=new JarOutputStream(Files.newOutputStream(Path.of("Folio.jar")),mf);var files=Files.list(bin)){
                for(Path file:files.toList())if(!file.getFileName().toString().startsWith("Checks")){
                    out.putNextEntry(new JarEntry(file.getFileName().toString()));Files.copy(file,out);out.closeEntry();
                }
            }
            System.out.println("Built Folio.jar");
        }finally{
            try(var files=Files.list(bin)){for(var file:files.toList())Files.delete(file);}
            Files.delete(bin);
        }
    }
}
