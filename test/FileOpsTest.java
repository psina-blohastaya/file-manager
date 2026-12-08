import java.nio.file.*;
public class FileOpsTest{
  static void tryCopy(Path d,String n,Path dst){
    try{FileOps.copy(d,n,dst);System.out.println(n+" -> OK");}
    catch(Exception e){System.out.println(n+" -> "+e.getClass().getSimpleName()+" "+e.getMessage());}
  }
  public static void main(String[] a)throws Exception{
    System.out.println("Java "+System.getProperty("java.version")+", "+System.getProperty("os.name"));
    Path base=Files.createTempDirectory("fm").toRealPath();
    Path src=Files.createDirectory(base.resolve("src")),dst=Files.createDirectory(base.resolve("dst"));
    Files.writeString(src.resolve("a.txt"),"hello");
    Files.write(src.resolve("big.bin"),new byte[3*1024*1024]);
    Files.writeString(base.resolve("secret.txt"),"secret");
    try{Files.createSymbolicLink(src.resolve("link.txt"),base.resolve("secret.txt"));}
    catch(Exception e){System.out.println("link.txt не создан: "+e.getClass().getSimpleName());}
    try{Files.createFile(src.resolve("<html><b>x"));}
    catch(Exception e){System.out.println("<html><b>x не создан: "+e.getClass().getSimpleName());}
    Files.createDirectory(src.resolve("sub"));
    Files.writeString(src.resolve("sub").resolve("file.txt"),"x");
    for(FileOps.FileInfo f:FileOps.list(src))System.out.println(f.name()+" | "+FileOps.size(f.size()));
    tryCopy(src,"a.txt",dst);
    tryCopy(src,"a.txt",dst);
    tryCopy(src,"../secret.txt",dst);
    tryCopy(src,"sub/../../secret.txt",dst);
    tryCopy(src,"sub/file.txt",dst);
    tryCopy(src,"link.txt",dst);
    tryCopy(src,"a.txt",src);
    tryCopy(src,"",dst);
    tryCopy(src,"nofile",dst);
    tryCopy(src,"big.bin",dst);
    System.out.println("dst: "+Files.readString(dst.resolve("a.txt"))+", files="+dst.toFile().list().length);
  }
}
