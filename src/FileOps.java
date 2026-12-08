import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class FileOps{
    record FileInfo(String name,long size){}

    static List<FileInfo> list(Path dir)throws IOException{
        List<FileInfo> res=new ArrayList<>();
        try(DirectoryStream<Path> ds=Files.newDirectoryStream(dir)){
            for(Path p:ds){
                String name=p.getFileName().toString();
                try{
                    //ссылки пропускаем, оставляем только файлы
                    BasicFileAttributes a=Files.readAttributes(p,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                    if(a.isRegularFile())res.add(new FileInfo(name,a.size()));
                }catch(IOException e){
                    res.add(new FileInfo(name,-1));
                }
            }
        }
        res.sort(Comparator.comparing(FileInfo::name));
        return res;
    }

    static String size(long b){
        if(b<0)return "нет доступа";
        if(b<1024)return b+" Б";
        String[] units={"КБ","МБ","ГБ","ТБ"};
        double s=b;
        int i=-1;
        //делит на 1024, пока число не станет маленьким
        while(s>=1024&&i<units.length-1){
            s/=1024;
            i++;
        }
        return String.format("%.1f %s",s,units[i]);
    }

    static void copy(Path dir,String name,Path dest)throws IOException{
        if(name==null||name.isEmpty())throw new IllegalArgumentException("Файл не выбран");
        Path src=dir.resolve(name).normalize();
        //если в имени было ../ то после normalize папка уже другая
        if(!dir.equals(src.getParent()))throw new IllegalArgumentException("Недопустимое имя файла");
        if(dir.equals(dest))throw new IllegalArgumentException("Папка назначения совпадает с исходной");
        if(!Files.isRegularFile(src,LinkOption.NOFOLLOW_LINKS))throw new IllegalArgumentException("Можно копировать только обычные файлы");
        //без REPLACE_EXISTING, поэтому существующий файл не заменится
        Files.copy(src,dest.resolve(src.getFileName()),LinkOption.NOFOLLOW_LINKS);
    }
}
