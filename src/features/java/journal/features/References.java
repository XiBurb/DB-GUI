package journal.features;

import journal.*;
import static journal.Ui.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

public final class References implements Feature {
    public void open(Desktop app,Model.Menu item){
        var picker=new ComboBox<Model.Menu>();picker.setId("reference-list");picker.getItems().addAll(app.referenceItems());
        picker.setConverter(new StringConverter<>() {
            public String toString(Model.Menu m){return m==null?"":I18n.text(m.title());}
            public Model.Menu fromString(String s){throw new UnsupportedOperationException();}
        });
        picker.setValue(item);var area=new StackPane();var root=box(14,label("Справочники","page-title"),picker,area);
        root.getStyleClass().add("workspace");VBox.setVgrow(area,Priority.ALWAYS);
        Runnable load=()->{var selected=picker.getValue();app.run(picker,()->app.db.access(selected.key(),"read"),m->area.getChildren().setAll(new TablePane(app,m)));};
        picker.setOnAction(e->load.run());var win=app.window("Справочники",root,app.stage,960,635);win.show();load.run();
    }
}
