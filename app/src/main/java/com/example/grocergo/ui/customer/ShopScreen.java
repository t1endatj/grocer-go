package com.example.grocergo.ui.customer;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.grocergo.data.DemoStore;
import com.example.grocergo.MainActivity;
import com.example.grocergo.ui.common.MarketViews;
import com.example.grocergo.R;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import static com.example.grocergo.util.Formatters.money;
import static com.example.grocergo.util.Formatters.searchKey;

import static com.example.grocergo.model.MarketData.*;
import static com.example.grocergo.ui.common.MarketViews.*;

// hiển thị danh mục mua hàng, chi tiết món và bảng thêm nhanh
public final class ShopScreen {
    private final MarketViews ui;
    private final DemoStore data;
    private final MainActivity app;
    private final String[] departments=departments();
    private List<Product> availableProducts;
    private int productId=1, productQuantity, department;
    private String productNote="", query="";
    private boolean expanded;

    public ShopScreen(MarketViews ui,DemoStore data,MainActivity app) {
        this.ui=ui;
        this.data=data;
        this.app=app;
    }

    public void restoreState(Bundle state) {
        productId=state.getInt("product",1);
        productQuantity=state.getInt("purchaseAmount");
        productNote=state.getString("productNote","");
        department=state.getInt("department");
        expanded=state.getBoolean("expanded");
        query=state.getString("query","");
    }

    public void saveState(Bundle state) {
        state.putInt("product",productId);
        state.putInt("purchaseAmount",productQuantity);
        state.putString("productNote",productNote);
        state.putInt("department",department);
        state.putBoolean("expanded",expanded);
        state.putString("query",query);
    }

    public void resetCatalog() {
        department=0;
        expanded=false;
        query="";
    }

    public boolean hasCatalogSelection() { return expanded || !query.isEmpty() || department!=0; }

    public void selectProduct(int id) {
        productId=id;
        Product item=data.marketProduct(id);
        productQuantity=item==null?1:defaultAmount(item);
        productNote="";
    }

    public void showCatalog() {
        availableProducts=data.marketCatalog();
        text(app.screen(),R.id.shop_street,data.address().street);
        get(app.screen(),R.id.shop_pin).setOnClickListener(v -> app.addresses());
        get(app.screen(),R.id.shop_address).setOnClickListener(v -> app.addresses());
        get(app.screen(),R.id.shop_order_updates).setOnClickListener(v -> app.orders());

        EditText search=get(app.screen(),R.id.search);
        search.setSaveEnabled(false);
        search.setText(query);
        search.setOnEditorActionListener((view,action,event) -> {
            if(action!=EditorInfo.IME_ACTION_SEARCH) return false;
            dismissSearch(search);
            return true;
        });
        ui.watch(search,value -> { query=value; drawProducts(false); });
        get(app.screen(),R.id.search_filter).setOnClickListener(v ->
            ui.pick("Danh mục",departments,department,this::selectDepartment));
        get(app.screen(),R.id.department_chip).setOnClickListener(v -> selectDepartment(0));
        get(app.screen(),R.id.query_chip).setOnClickListener(v -> {
            if(search.hasFocus()) dismissSearch(search);
            search.setText("");
        });
        get(app.screen(),R.id.banner_action).setOnClickListener(v -> selectDepartment(1));
        drawCategories();
        drawProducts(true);
    }

    private void dismissSearch(EditText search) {
        ((InputMethodManager)search.getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
        search.clearFocus();
    }

    private void selectDepartment(int department) {
        this.department=department;
        expanded=false;
        drawCategories();
        drawProducts(true);
    }

    private void drawCategories() {
        LinearLayout row=get(app.screen(),R.id.categories);
        row.removeAllViews();
        int[] categories={PRODUCE,MEAT,DRY_GOODS,SEASONING};
        int[] photos={R.drawable.market_tomato,R.drawable.market_fish,R.drawable.market_rice,R.drawable.market_cooking_oil};
        for(int i=0;i<categories.length;i++) {
            int selected=categories[i];
            View item=ui.inflate(R.layout.view_category,row);
            ImageView photo=get(item,R.id.photo);
            ui.productThumbnail(photo,photos[i]);
            TextView label=get(item,R.id.label);
            label.setText(departments[selected]);
            label.setTextColor(ui.color(department==selected?R.color.forest:R.color.ink));
            if(department==selected) label.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
            item.setSelected(department==selected);
            item.setContentDescription(departments[selected]);
            LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1);
            if(i<categories.length-1) slot.setMarginEnd(ui.dp(6));
            row.addView(item,slot);
            item.setOnClickListener(v -> selectDepartment(selected));
        }
    }

    private void drawProducts(boolean animateResults) {
        View results=get(app.screen(),R.id.shop_results);
        results.animate().cancel();
        results.setAlpha(1f);
        results.setTranslationY(0f);

        String query=searchKey(this.query.trim());
        boolean home=query.isEmpty() && department==0;
        boolean shelf=home && !expanded;
        bindShopHeading(query,home,shelf);
        updateFilterChips(!query.isEmpty());
        showProductResults(filterProducts(query),shelf);
        if(animateResults) {
            results.setAlpha(.8f);
            results.setTranslationY(ui.dp(5));
            results.animate().alpha(1f).translationY(0f).setDuration(180L).start();
        }
    }

    // lọc món theo danh mục và từ khóa, mỗi nhóm thịt hiện một thẻ
    private List<Product> filterProducts(String query) {
        List<Product> matches=new ArrayList<>();
        Set<String> groups=new HashSet<>();
        for(Product product:availableProducts) {
            if(department!=0 && product.department!=department) continue;
            String group=product.meatGroup();
            if(!searchKey(product.name+" "+group).contains(query)) continue;
            if(group.isEmpty() || groups.add(group)) matches.add(product);
        }
        return matches;
    }

    private void bindShopHeading(String query,boolean home,boolean shelf) {
        LinearLayout heading=get(app.screen(),R.id.shelf_heading);
        heading.removeAllViews();
        visible(get(app.screen(),R.id.banner),shelf);
        String title=!query.isEmpty()?"Kết quả tìm kiếm":department!=0?
            departments[department]:expanded?"Tất cả món":"Gợi ý hôm nay";
        ui.heading(heading,title,expanded?"Thu gọn":"Xem tất cả",home?() -> {
            expanded=!expanded; drawProducts(true);
        }:null);
        visible(get(app.screen(),R.id.shelf_scroll),shelf);
    }

    private void showProductResults(List<Product> products,boolean shelf) {
        LinearLayout items=get(app.screen(),R.id.items), strip=get(app.screen(),R.id.shelf);
        items.removeAllViews();
        strip.removeAllViews();
        if(products.isEmpty()) {
            ui.emptyState(items,R.drawable.ic_search,"Không có món phù hợp",
                "Thử đổi từ khóa hoặc chọn danh mục khác.","Xóa bộ lọc",app::shop);
        } else if(shelf) {
            for(Product product:products) {
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(ui.dp(146),ViewGroup.LayoutParams.WRAP_CONTENT);
                p.rightMargin=ui.dp(9);
                strip.addView(productTile(strip,product),p);
            }
        } else {
            showProductGrid(items,products);
        }
    }

    private void showProductGrid(LinearLayout items,List<Product> products) {
        LinearLayout row=null;
        for(int i=0;i<products.size();i++) {
            if(i%2==0) row=ui.row(items,9);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
            if(i%2==0) p.rightMargin=ui.dp(8);
            row.addView(productTile(row,products.get(i)),p);
        }
        if(products.size()%2==1 && row!=null) row.addView(new View(items.getContext()),new LinearLayout.LayoutParams(0,1,1));
    }

    private void updateFilterChips(boolean hasQuery) {
        TextView departmentChip=get(app.screen(),R.id.department_chip);
        TextView queryChip=get(app.screen(),R.id.query_chip);
        boolean hasDepartment=department!=0;
        visible(get(app.screen(),R.id.active_filter_bar),hasDepartment || hasQuery);
        visible(departmentChip,hasDepartment);
        visible(queryChip,hasQuery);
        if(hasDepartment) {
            String name=departments[department];
            departmentChip.setText(name);
            departmentChip.setContentDescription("Bỏ lọc danh mục "+name);
        }
        if(hasQuery) {
            String keyword=query.trim();
            queryChip.setText(keyword);
            queryChip.setContentDescription("Xóa từ khóa "+keyword);
        }
    }

    private View productTile(LinearLayout parent,Product item) {
        View tile=ui.inflate(R.layout.view_product,parent);
        ui.productThumbnail(get(tile,R.id.photo),item.image);
        String group=item.meatGroup();
        text(tile,R.id.label,group.isEmpty()?item.name:group);
        text(tile,R.id.note,group.isEmpty()?(item.byWeight()?"Giá ước tính":""):"Chọn phần thịt");
        text(tile,R.id.amount,money(item.price)+" / "+item.unit);
        View add=get(tile,R.id.add);
        add.setContentDescription("Thêm nhanh "+(group.isEmpty()?item.name:group));
        add.setOnClickListener(v -> quickAdd(item));
        tile.setOnClickListener(v -> app.detail(item.id));
        return tile;
    }

    private int defaultAmount(Product item) { return item.byWeight()?0:1; }

    private List<Product> variants(Product item) {
        List<Product> parts=new ArrayList<>();
        String group=item.meatGroup();
        if(!group.isEmpty()) {
            for(Product part:availableProducts) if(group.equals(part.meatGroup())) parts.add(part);
        }
        return parts;
    }

    // cho chọn phần thịt đang giao được và hiện giá của từng phần
    private void choosePart(LinearLayout target,Product item,java.util.function.Consumer<Product> choose) {
        List<Product> parts=variants(item);
        if(parts.isEmpty()) return;
        String[] labels=new String[parts.size()];
        int selected=0;
        for(int i=0;i<parts.size();i++) {
            Product part=parts.get(i);
            if(part.id==item.id) selected=i;
            labels[i]=part.name+" · "+money(part.price)+" / "+part.priceUnit();
        }
        int current=selected;
        ui.link(target,"Phần thịt",item.name,R.drawable.ic_list,() ->
            ui.pick(item.meatGroup(),labels,current,index -> choose.accept(parts.get(index))));
    }

    private void quickAdd(Product item) {
        EditText search=get(app.screen(),R.id.search);
        if(search.hasFocus()) dismissSearch(search);
        View panel=ui.inflate(R.layout.view_quick_add,null);
        EditText note=ui.lineNoteField(get(panel,R.id.quick_note),"");
        Dialog dialog=ui.showBottomSheet(panel,"Thêm món vào giỏ");
        get(panel,R.id.quick_close).setOnClickListener(v -> dialog.dismiss());
        bindQuickAmount(panel,item,note,dialog);
    }

    // cập nhật khối lượng, giá và nút thêm khi khách đổi phần thịt hoặc nhập số
    private void bindQuickAmount(View panel,Product item,EditText note,Dialog dialog) {
        text(panel,R.id.label,item.name);
        text(panel,R.id.note,money(item.price)+" / "+item.priceUnit());
        MarketViews.<ImageView>get(panel,R.id.photo).setImageResource(item.image);
        LinearLayout options=get(panel,R.id.quick_options);
        options.removeAllViews();
        choosePart(options,item,part -> bindQuickAmount(panel,part,note,dialog));
        int max=data.cartRoom(item.id);
        Button add=get(panel,R.id.quick_add);
        int[] amount={defaultAmount(item)};
        updateAddButton(add,item,amount[0],max);
        if(max>0) PurchaseAmount.bind(ui,options,item,amount[0],() -> max,value -> {
            amount[0]=value;
            updateAddButton(add,item,value,max);
        });
        add.setOnClickListener(v -> {
            if(app.addToCart(item.id,amount[0],note.getText().toString())) {
                dialog.dismiss();
                app.updateCustomerTabs();
            }
        });
    }

    // dựng chi tiết món và giới hạn số lượng theo chỗ còn lại trong giỏ
    public void showProduct() {
        availableProducts=data.marketCatalog();
        Product item=data.marketProduct(productId);
        if(item==null) {
            ui.emptyState(get(app.screen(),R.id.items),R.drawable.ic_search,"Món không còn bán",
                "Chọn món khác tại Đi chợ.","Đi chợ",app::shop);
            return;
        }
        bindProductOverview(item);

        int max=item.price>0?data.cartRoom(item.id):0;
        productQuantity=Math.max(defaultAmount(item),Math.min(productQuantity,max));
        Button add=bindProductActions(item,max);
        LinearLayout options=ui.card(get(app.screen(),R.id.tools));
        choosePart(options,item,part -> {
            productId=part.id;
            productQuantity=defaultAmount(part);
            app.refresh();
        });
        if(max>0) PurchaseAmount.bind(ui,options,item,productQuantity,() -> max,value -> {
            productQuantity=value;
            updateAddButton(add,item,value,max);
        });
        if(item.price>0) ui.watch(ui.lineNoteField(options,productNote),value -> productNote=value);
        LinearLayout description=ui.card(get(app.screen(),R.id.tools));
        ui.title(description,"Mô tả");
        ui.note(description,item.description);
    }

    private void bindProductOverview(Product p) {
        MarketViews.<ImageView>get(app.screen(),R.id.detail_photo).setImageResource(p.image);
        LinearLayout heading=get(app.screen(),R.id.hero);
        View details=ui.inflate(R.layout.view_product_heading,heading);
        text(details,R.id.label,p.name);
        text(details,R.id.note,p.price>0?"Giá ước tính / "+p.priceUnit():"Chưa giao đến địa chỉ đã chọn");
        text(details,R.id.amount,p.price>0?money(p.price):"");
        ui.append(heading,details,2);
        LinearLayout facts=get(app.screen(),R.id.items);
        ui.heading(facts,"Thông tin sản phẩm","",null);
        LinearLayout info=ui.card(facts);
        productFact(info,R.drawable.ic_list,"Danh mục",departments[p.department]);
        productFact(info,R.drawable.ic_pin,"Xuất xứ",p.origin);
        productFact(info,R.drawable.ic_clock,"Bảo quản",p.storage);
    }

    private Button bindProductActions(Product item,int max) {
        View footer=app.actionFooter(R.layout.view_product_actions);
        Button add=get(footer,R.id.detail_add);
        updateAddButton(add,item,productQuantity,max);
        add.setOnClickListener(v -> {
            if(app.addToCart(item.id,productQuantity,productNote)) productNote="";
            app.refresh();
        });
        View cart=get(footer,R.id.detail_cart);
        visible(cart,!data.cartLines().isEmpty());
        cart.setOnClickListener(v -> app.cart());
        return add;
    }

    private void updateAddButton(Button button,Product item,int amount,int max) {
        boolean valid=amount>0 && amount<=max;
        button.setEnabled(valid);
        if(valid) button.setText("Thêm vào giỏ · "+money(item.estimatedTotal(amount)));
        else if(max==0) button.setText(item.price==0?"Chưa giao được":"Đã đạt giới hạn");
        else button.setText("Nhập khối lượng");
    }

    private void productFact(LinearLayout info,int icon,String label,String value) {
        View row=ui.inflate(R.layout.view_product_fact,info);
        MarketViews.<ImageView>get(row,R.id.glyph).setImageResource(icon);
        text(row,R.id.label,label);
        text(row,R.id.amount,value);
        info.addView(row);
    }

}
