package journal.features;

import journal.*;

public final class Grades implements Feature {
    public void open(Desktop desktop,Model.Menu item){
        desktop.show(item.title(),new TablePane(desktop,item));
    }
}
