import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.nio.file.*;

public class FileManager extends JFrame{
    private Path dir;
    private final DefaultTableModel model=new DefaultTableModel(new String[]{"Имя","Размер"},0){
        public boolean isCellEditable(int r,int c){return false;}
    };
    private final JTable table=new JTable(model);
    private final JLabel pathLabel=new JLabel("Папка не выбрана");
    private final JButton openBtn=new JButton("Открыть папку");
    private final JButton copyBtn=new JButton("Копировать в...");

    public FileManager(){
        super("Файловый менеджер");
        //Swing показывает текст, начинающийся с <html>, как HTML.
        //Отключаем это, чтобы имя файла показывалось как есть
        DefaultTableCellRenderer r=new DefaultTableCellRenderer();
        r.putClientProperty("html.disable",true);
        table.setDefaultRenderer(Object.class,r);
        pathLabel.putClientProperty("html.disable",true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        JPanel top=new JPanel(new BorderLayout(5,5));
        top.add(openBtn,BorderLayout.WEST);
        top.add(pathLabel,BorderLayout.CENTER);
        add(top,BorderLayout.NORTH);
        add(new JScrollPane(table),BorderLayout.CENTER);
        add(copyBtn,BorderLayout.SOUTH);

        openBtn.addActionListener(e->openDir());
        copyBtn.addActionListener(e->copyFile());
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(600,400);
        setLocationRelativeTo(null);
    }

    private Path askDir(String title){
        JFileChooser ch=new JFileChooser();
        ch.setDialogTitle(title);
        ch.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if(ch.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)return null;
        try{
            return ch.getSelectedFile().toPath().toRealPath();
        }catch(IOException e){
            JOptionPane.showMessageDialog(this,"Папка недоступна");
            return null;
        }
    }

    private void openDir(){
        Path p=askDir("Выберите папку");
        if(p==null)return;
        dir=p;
        pathLabel.setText(dir.toString());
        model.setRowCount(0);
        try{
            for(FileOps.FileInfo f:FileOps.list(dir))model.addRow(new Object[]{f.name(),FileOps.size(f.size())});
        }catch(IOException e){
            JOptionPane.showMessageDialog(this,"Не удалось прочитать папку");
        }
    }

    private void copyFile(){
        int row=table.getSelectedRow();
        if(dir==null||row<0){
            JOptionPane.showMessageDialog(this,"Сначала выберите файл");
            return;
        }
        String name=(String)model.getValueAt(row,0);
        Path dest=askDir("Куда копировать");
        if(dest==null)return;
        Path src=dir;
        setButtons(false);
        //в отдельном потоке, а то окно висит на больших файлах
        new Thread(()->{
            String msg="Файл скопирован";
            try{
                FileOps.copy(src,name,dest);
            }catch(IllegalArgumentException e){
                msg=e.getMessage();
            }catch(FileAlreadyExistsException e){
                msg="В папке назначения уже есть файл с таким именем";
            }catch(AccessDeniedException e){
                msg="Нет прав доступа";
            }catch(IOException e){
                msg="Ошибка при копировании";
            }
            String m=msg;
            SwingUtilities.invokeLater(()->{
                setButtons(true);
                JOptionPane.showMessageDialog(this,m);
            });
        }).start();
    }

    private void setButtons(boolean on){
        openBtn.setEnabled(on);
        copyBtn.setEnabled(on);
    }

    public static void main(String[] args){
        SwingUtilities.invokeLater(()->new FileManager().setVisible(true));
    }
}
