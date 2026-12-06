package com.example.grocergo;

import static com.example.grocergo.MarketData.Address;

final class DemoOffers {
    private static final int THAO_DIEN=1, AN_KHANH=2, BOTH=THAO_DIEN | AN_KHANH;
    private static final Offer[] OFFERS={
        new Offer(1,BOTH,18000), new Offer(1,THAO_DIEN,20000), new Offer(1,AN_KHANH,22000),
        new Offer(2,BOTH,26000), new Offer(2,THAO_DIEN,28000),
        new Offer(3,BOTH,48000), new Offer(3,AN_KHANH,52000),
        new Offer(4,BOTH,69000), new Offer(4,THAO_DIEN,71000), new Offer(4,AN_KHANH,73000),
        new Offer(5,THAO_DIEN,39000), new Offer(5,THAO_DIEN,41000),
        new Offer(6,BOTH,32000), new Offer(6,AN_KHANH,34000)
    };

    private DemoOffers() {}

    static int estimatedPrice(int productId,Address address) {
        // The two address ranges stand in for delivery areas in the offline demo.
        int area=address.tenths<=25?THAO_DIEN:AN_KHANH;
        int total=0, count=0;
        for(Offer offer:OFFERS) {
            if(offer.productId==productId && (offer.areas & area)!=0) {
                total+=offer.price;
                count++;
            }
        }
        return count==0?0:(total+count/2)/count;
    }

    private static final class Offer {
        final int productId, areas, price;

        Offer(int productId,int areas,int price) {
            this.productId=productId;
            this.areas=areas;
            this.price=price;
        }
    }
}
