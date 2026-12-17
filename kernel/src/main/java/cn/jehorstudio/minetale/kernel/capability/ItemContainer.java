package cn.jehorstudio.minetale.kernel.capability;

import cn.jehorstudio.minetale.kernel.lib.item.ItemInstance;

import java.util.ArrayList;
import java.util.List;

public interface ItemContainer {

    /**返回物品容器的尺寸*/
    int size();

    ItemInstance get(int slotIndex);

    /**指定槽位索引、物品ID、数量进行删除
     * <p>返回实际删除的数量
     * */
    int remove(int slotIndex, String itemID, int count);

    default int remove(int slotIndex, String itemID)
    {return remove(slotIndex, itemID, 1);}

    int add(ItemInstance item);

    int add(ItemInstance item, int slotIndex);

    default List<Integer> find(String itemID){
        List<Integer> result = new ArrayList<>();

        for (int i=0;i < size(); i++){
            ItemInstance item=get(i);

            if (item != null &&
                item.prototype().ID.equals(itemID)){
                result.add(i);
            }
        }

        return result;
    }
}
