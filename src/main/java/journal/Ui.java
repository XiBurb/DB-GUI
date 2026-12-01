package journal;

import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.geometry.*;
import java.util.*;
import java.text.Collator;
import java.math.BigDecimal;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

public final class Ui {
    private Ui(){}
    public static Label label(String text,String style){var n=new Label(I18n.text(text));n.getStyleClass().add(style);n.setWrapText(true);return n;}
    public static Button button(String text,String id,String style,Runnable action){
        var b=new Button(I18n.text(text));b.setId(id);b.getStyleClass().add(style);b.setOnAction(e->action.run());return b;
    }
    public static ComboBox<String> languagePicker(String code,String id){
        var picker=new ComboBox<String>();picker.setId(id);picker.getItems().addAll("Русский","English");
        picker.getSelectionModel().select("en".equals(code)?1:0);
        return picker;
    }
    public static String selectedLanguage(ComboBox<String> picker){
        return picker.getSelectionModel().getSelectedIndex()==1?"en":"ru";
    }
    public static VBox box(double spacing,Node... children){return new VBox(spacing,children);}
    public static VBox panel(Node... children){var p=box(14,children);p.getStyleClass().add("panel");return p;}
    public static VBox field(String title,Control control){
        return field(label(title,"field-label"),control);
    }
    public static VBox field(Label caption,Control control){
        caption.setLabelFor(control);control.setMaxWidth(Double.MAX_VALUE);
        return box(5,caption,control);
    }
    public static HBox bar(Node... children){var b=new HBox(10,children);b.setAlignment(Pos.CENTER_LEFT);return b;}
    public static Region spacer(){var r=new Region();HBox.setHgrow(r,Priority.ALWAYS);return r;}
    public static ScrollPane scroll(Node node){var s=new ScrollPane(node);s.setFitToWidth(true);s.setPannable(false);return s;}
    public static GridPane grid(){var g=new GridPane();g.setHgap(14);g.setVgap(14);return g;}
    public static void columns(GridPane grid,int n){for(int i=0;i<n;i++){var c=new ColumnConstraints();c.setPercentWidth(100.0/n);c.setHgrow(Priority.ALWAYS);grid.getColumnConstraints().add(c);}}
    public static <T> TableColumn<T,String> column(String label,double width,java.util.function.Function<T,String> value){
        var col=new TableColumn<T,String>(I18n.text(label));col.setPrefWidth(width);
        col.setCellValueFactory(c->new ReadOnlyStringWrapper(Objects.toString(value.apply(c.getValue()),"")));
        var collator=Collator.getInstance(Locale.getDefault());
        col.setComparator((a,b)->{
            if(a.matches("-?\\d+(\\.\\d+)?") && b.matches("-?\\d+(\\.\\d+)?"))return new BigDecimal(a).compareTo(new BigDecimal(b));
            return collator.compare(a,b);
        });
        col.setCellFactory(ignored->new TableCell<>(){
            @Override protected void updateItem(String text,boolean empty){
                super.updateItem(text,empty);setText(empty?null:text);
                setTooltip(empty || text==null || text.isEmpty()?null:new Tooltip(text));
            }
        });
        return col;
    }
    public static File target(Window owner,String title,String ext){
        var chooser=new FileChooser();chooser.setTitle(I18n.text("Сохранить файл"));chooser.setInitialFileName(I18n.text(title)+"."+ext);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(ext.toUpperCase(Locale.ROOT),"*."+ext));
        return chooser.showSaveDialog(owner);
    }
    public static void png(Path dest,Node chart) throws IOException {
        var image=chart.snapshot(null,null);
        javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(image,null),"png",dest.toFile());
    }
    public static void csv(Path dest,Model.Rows result,List<String> titles) throws IOException {
        try(var out=Files.newBufferedWriter(dest,StandardCharsets.UTF_8)){
            out.write('\ufeff');csvLine(out,titles);
            for(var row:result.rows())csvLine(out,result.columns().stream().map(row::get).toList());
        }
    }
    private static void csvLine(Writer out,List<String> cells)throws IOException {
        var escaped=new ArrayList<String>();
        for(String s:cells){String v=Objects.toString(s,"");if(v.stripLeading().matches("(?s)^[=+@-].*"))v="'"+v;
            escaped.add("\""+v.replace("\"","\"\"")+"\"");}
        out.write(String.join(";",escaped));out.write("\r\n");
    }
}
