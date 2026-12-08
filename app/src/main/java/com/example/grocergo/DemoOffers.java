package com.example.grocergo;

import java.util.ArrayList;
import java.util.List;
import static com.example.grocergo.MarketData.*;

// chuẩn bị danh mục mẫu theo từng gian hàng và khu vực giao
final class DemoOffers {
    static final int THAO_DIEN=1, AN_KHANH=2, BOTH=THAO_DIEN | AN_KHANH;

    private DemoOffers() {}

    static List<Listing> seed() {
        List<Listing> list=new ArrayList<>();
        String[] sellers={"S01","S01","S03","S02","S01","S04"};
        for(Product product:catalog()) {
            String unit=product.byWeight()?"kg":product.unit;
            int price=product.byWeight()?product.price*1000/product.grams:product.price;
            list.add(new Listing(product.id,product.id,sellers[product.id-1],product.id==5?THAO_DIEN:BOTH,
                product.name,price,product.department-1,unit,true));
        }
        list.add(new Listing(101,1,"S05",THAO_DIEN,"Dưa leo baby",40000,0,"kg",true));
        list.add(new Listing(102,3,"S06",AN_KHANH,"Đùi gà tươi",104000,1,"kg",true));
        list.add(new Listing(103,4,"S07",BOTH,"Cá chẽm tươi",142000,1,"kg",true));
        list.add(new Listing(104,5,"S05",THAO_DIEN,"Bơ Hass",82000,0,"kg",true));
        list.add(new Listing(105,6,"S08",AN_KHANH,"Gạo thơm",34000,2,"gói",true));
        addMeat(list,7,"Cánh gà",82000,"S03");
        addMeat(list,8,"Ức gà",94000,"S03");
        addMeat(list,9,"Đùi vịt",98000,"S06");
        addMeat(list,10,"Ức vịt",125000,"S06");
        addMeat(list,11,"Ba rọi heo",142000,"S03");
        addMeat(list,12,"Sườn non heo",160000,"S03");
        addMeat(list,13,"Thăn bò",258000,"S06");
        addMeat(list,14,"Bắp bò",238000,"S06");
        return list;
    }

    private static void addMeat(List<Listing> list,int id,String name,int price,String seller) {
        list.add(new Listing(id,id,seller,BOTH,name,price,1,"kg",true));
    }

    static int area(Address address) {
        if(address.point==null) return address.tenths<=25?THAO_DIEN:AN_KHANH;
        return address.point.distanceTo(MarketData.THAO_DIEN)<=address.point.distanceTo(MarketData.AN_KHANH)
            ?THAO_DIEN:AN_KHANH;
    }

    static int gramsPerUnit(Listing item) {
        if(item.unit.equals("kg")) return 1000;
        if(item.unit.equals("g")) return 1;
        return 0;
    }

    // tạo dữ liệu món hiển thị từ thông tin sạp và giá đã tính
    static Product snapshot(Listing item,String shop,int price) {
        Product template=template(item.productId,item.department);
        int basis=gramsPerUnit(item);
        if(basis==0) basis=item.productId==6?1000:1;
        return new Product(item.productId,item.name,item.department+1,template.image,price,basis,item.unit,shop,
            item.productId==template.id?template.origin:"Theo gian hàng",
            template.storage,item.productId==template.id?template.description:"Thực phẩm do gian hàng cung cấp.",
            new String[]{"Để nguyên"},new int[]{0});
    }

    static Product template(int id,int department) {
        for(Product product:catalog()) if(product.id==id) return product;
        return product(department==0?1:department==1?3:6);
    }

}
