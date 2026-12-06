package com.example.grocergo.ui.shop;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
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
import com.example.grocergo.DemoStore;
import com.example.grocergo.MainActivity;
import com.example.grocergo.MarketViews;
import com.example.grocergo.R;
import java.util.ArrayList;
import java.util.List;
import static com.example.grocergo.MarketData.*;
import static com.example.grocergo.MarketViews.*;

public final class ShopScreen {
    private final MarketViews ui;
    private final DemoStore data;
    private final MainActivity app;
    private final String[] departments=departments();
    private int productId=1, productQuantity=1, department;
    private String productNote="", query="";
    private boolean expanded;

    public ShopScreen(MarketViews ui,DemoStore data,MainActivity app) {
        this.ui=ui;
        this.data=data;
        this.app=app;
    }

    public void restoreState(Bundle state) {
        productId=state.getInt("product",1);
        productQuantity=state.getInt("quantity",1);
        productNote=state.getString("productNote","");
        department=state.getInt("department");
        expanded=state.getBoolean("expanded");
        query=state.getString("query","");
    }

    public void saveState(Bundle state) {
        state.putInt("product",productId);
        state.putInt("quantity",productQuantity);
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
        productQuantity=1;
        productNote="";
    }

    public void showCatalog() {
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
        int[] photos={R.drawable.market_basket,R.drawable.market_tomato,R.drawable.market_fish,R.drawable.market_rice};
        int[] tints={0xfff2dcea,0xffdcebef,0xfff3e4cb,0xffe9edd2};
        for(int i=0;i<departments.length;i++) {
            int selected=i;
            View item=ui.inflate(R.layout.view_category,row);
            ImageView photo=get(item,R.id.photo);
            photo.setImageResource(photos[i]);
            int border=department==i && i!=0?ui.color(R.color.forest):Color.WHITE;
            ui.colorPlate(photo,tints[i],border,19);
            text(item,R.id.label,departments[i]);
            item.setSelected(department==i);
            row.addView(item,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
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

    private List<Product> filterProducts(String query) {
        List<Product> matches=new ArrayList<>();
        for(Product product:catalog()) {
            if((department==0 || product.department==department)
                && data.estimatedPrice(product.id)>0 && searchKey(product.name).contains(query)) matches.add(product);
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
        MarketViews.<ImageView>get(tile,R.id.photo).setImageResource(item.image);
        text(tile,R.id.label,item.name);
        text(tile,R.id.note,"Ước tính / "+weight(item.grams));
        text(tile,R.id.amount,money(data.estimatedPrice(item.id)));
        View add=get(tile,R.id.add);
        add.setContentDescription("Thêm nhanh "+item.name);
        add.setOnClickListener(v -> quickAdd(item));
        tile.setOnClickListener(v -> app.detail(item.id));
        return tile;
    }

    private void quickAdd(Product item) {
        EditText search=get(app.screen(),R.id.search);
        if(search.hasFocus()) dismissSearch(search);
        View panel=ui.inflate(R.layout.view_quick_add,null);
        text(panel,R.id.label,item.name);
        text(panel,R.id.note,money(data.estimatedPrice(item.id))+" / "+weight(item.grams));
        MarketViews.<ImageView>get(panel,R.id.photo).setImageResource(item.image);

        EditText note=ui.lineNoteField(get(panel,R.id.quick_note),"");
        int[] quantity={1};
        int room=data.cartRoom(item.id);
        View less=get(panel,R.id.quick_less), more=get(panel,R.id.quick_more);
        less.setContentDescription("Giảm "+weight(item.grams));
        more.setContentDescription("Tăng "+weight(item.grams));
        Button add=get(panel,R.id.quick_add);
        Runnable update=() -> {
            quantity[0]=Math.max(1,Math.min(quantity[0],room));
            Line choice=data.estimateLine(item.id,quantity[0]);
            text(panel,R.id.quick_weight,weight(choice.grams()));
            less.setEnabled(quantity[0]>1);
            less.setAlpha(less.isEnabled()?1f:.45f);
            more.setEnabled(quantity[0]<room);
            more.setAlpha(more.isEnabled()?1f:.45f);
            add.setEnabled(room>0);
            add.setText(room>0?"Thêm vào giỏ · "+money(choice.price()):"Đã đạt giới hạn");
        };
        less.setOnClickListener(v -> { quantity[0]--; update.run(); });
        more.setOnClickListener(v -> { quantity[0]++; update.run(); });
        update.run();
        Dialog dialog=ui.showBottomSheet(panel,"Thêm "+item.name+" vào giỏ");
        get(panel,R.id.quick_close).setOnClickListener(v -> dialog.dismiss());
        add.setOnClickListener(v -> {
            if(app.addToCart(item.id,quantity[0],note.getText().toString())) {
                dialog.dismiss();
                app.updateCustomerTabs();
            }
        });
    }

    public void showProduct() {
        Product p=product(productId);
        int price=data.estimatedPrice(p.id);
        bindProductOverview(p,price);

        int room=price>0?data.cartRoom(p.id):0;
        productQuantity=Math.max(1,Math.min(productQuantity,room));
        Line selection=data.estimateLine(p.id,productQuantity);
        if(price>0) bindProductOptions(selection,room);

        LinearLayout description=ui.card(get(app.screen(),R.id.tools));
        ui.title(description,"Mô tả"); ui.note(description,p.description);
        bindProductActions(selection,price>0,room>0);
    }

    private void bindProductOverview(Product p,int price) {
        MarketViews.<ImageView>get(app.screen(),R.id.detail_photo).setImageResource(p.image);
        LinearLayout heading=get(app.screen(),R.id.hero);
        View details=ui.inflate(R.layout.view_product_heading,heading);
        text(details,R.id.label,p.name);
        text(details,R.id.note,price>0?"Giá ước tính mỗi "+weight(p.grams):"Chưa giao đến địa chỉ đã chọn");
        text(details,R.id.amount,price>0?money(price):"");
        ui.append(heading,details,2);
        LinearLayout facts=get(app.screen(),R.id.items);
        ui.heading(facts,"Thông tin sản phẩm","",null);
        LinearLayout info=ui.card(facts);
        productFact(info,R.drawable.ic_list,"Danh mục",departments[p.department]);
        productFact(info,R.drawable.ic_pin,"Xuất xứ",p.origin);
        productFact(info,R.drawable.ic_clock,"Bảo quản",p.storage);
    }

    private void bindProductOptions(Line selection,int room) {
        LinearLayout options=ui.card(get(app.screen(),R.id.tools));
        ui.title(options,"Số lượng");
        ui.quantity(options,weight(selection.grams()),selection.quantity()>1,selection.quantity()<room,
            () -> { productQuantity--; app.refresh(); },() -> { productQuantity++; app.refresh(); });
        ui.watch(ui.lineNoteField(options,productNote),value -> productNote=value);
    }

    private void bindProductActions(Line selection,boolean deliverable,boolean canAdd) {
        View footer=app.actionFooter(R.layout.view_product_actions);
        Button add=get(footer,R.id.detail_add);
        add.setText(canAdd?"Thêm vào giỏ · "+money(selection.price()):deliverable?"Đã đạt giới hạn":"Chưa giao được");
        add.setEnabled(canAdd);
        add.setOnClickListener(v -> {
            if(app.addToCart(selection.productId,selection.quantity(),productNote)) productNote="";
            app.refresh();
        });
        View cart=get(footer,R.id.detail_cart);
        visible(cart,!data.cartLines().isEmpty());
        cart.setOnClickListener(v -> app.cart());
    }

    private void productFact(LinearLayout info,int icon,String label,String value) {
        View row=ui.inflate(R.layout.view_product_fact,info);
        MarketViews.<ImageView>get(row,R.id.glyph).setImageResource(icon);
        text(row,R.id.label,label);
        text(row,R.id.amount,value);
        info.addView(row);
    }

}
