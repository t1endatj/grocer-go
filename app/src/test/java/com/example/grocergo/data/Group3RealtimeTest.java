package com.example.grocergo.data;

import static org.junit.Assert.*;

import com.example.grocergo.MainActivity;
import com.example.grocergo.MainActivity.Page;
import org.junit.Test;

/** Unit tests cho Nhóm 3 (Realtime / TC-31): hằng số chu kỳ polling và phủ màn hình cần refresh. */
public class Group3RealtimeTest {
  @Test
  public void tc31_pollingIntervalConstantIsFourSeconds() {
    assertEquals(4L, RemoteActions.POLL_INTERVAL_SECONDS);
  }

  @Test
  public void tc31_showsOrderQueueIncludesDriverRouteReceiptAndAdminComplaints() {
    // 4 màn mới bổ sung theo yêu cầu TC-31
    assertTrue(MainActivity.showsOrderQueue(Page.DRIVER));
    assertTrue(MainActivity.showsOrderQueue(Page.DRIVER_ROUTE));
    assertTrue(MainActivity.showsOrderQueue(Page.RECEIPT));
    assertTrue(MainActivity.showsOrderQueue(Page.ADMIN_COMPLAINTS));

    // Các màn sẵn có vẫn được giữ nguyên
    assertTrue(MainActivity.showsOrderQueue(Page.TRACKING));
    assertTrue(MainActivity.showsOrderQueue(Page.ORDERS));
    assertTrue(MainActivity.showsOrderQueue(Page.SELLER));
    assertTrue(MainActivity.showsOrderQueue(Page.SELLER_DETAIL));
    assertTrue(MainActivity.showsOrderQueue(Page.ADMIN_ORDERS));

    // Các màn nhập liệu / giỏ hàng không bị auto-reload mất nội dung đang nhập
    assertFalse(MainActivity.showsOrderQueue(Page.CART));
    assertFalse(MainActivity.showsOrderQueue(Page.CHECKOUT));
    assertFalse(MainActivity.showsOrderQueue(Page.LOGIN));
    assertFalse(MainActivity.showsOrderQueue(Page.COMPLAINT));

    // onlineSafeToRefresh cũng phủ đủ cả 4 màn này
    assertTrue(MainActivity.onlineSafeToRefresh(Page.DRIVER));
    assertTrue(MainActivity.onlineSafeToRefresh(Page.DRIVER_ROUTE));
    assertTrue(MainActivity.onlineSafeToRefresh(Page.RECEIPT));
    assertTrue(MainActivity.onlineSafeToRefresh(Page.ADMIN_COMPLAINTS));
  }
}
