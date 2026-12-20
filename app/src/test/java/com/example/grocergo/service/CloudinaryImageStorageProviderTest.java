package com.example.grocergo.service;

import java.io.IOException;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Kiểm thử đơn vị cho {@link CloudinaryImageStorageProvider}.
 */
public class CloudinaryImageStorageProviderTest {

    @Test
    public void endpointFolderAndManagedUrlCheck_workCorrectly() {
        CloudinaryImageStorageProvider provider = new CloudinaryImageStorageProvider("grocergo_demo", "unsigned_preset");

        assertEquals("cloudinary", provider.providerId());
        assertEquals("https://api.cloudinary.com/v1_1/grocergo_demo/image/upload", provider.uploadEndpoint());
        assertEquals("grocergo/scale", provider.folderFor(ImageCategory.SCALE));
        assertEquals("grocergo/handover", provider.folderFor(ImageCategory.HANDOVER));
        assertEquals("grocergo/complaint", provider.folderFor(ImageCategory.COMPLAINT));

        assertTrue(provider.isManaged("https://res.cloudinary.com/grocergo_demo/image/upload/v1/grocergo/scale/a.jpg"));
        assertFalse(provider.isManaged("https://res.cloudinary.com/other_cloud/image/upload/v1/a.jpg"));
        assertFalse(provider.isManaged("/data/user/0/com.example.grocergo/files/scale.jpg"));
    }

    @Test
    public void parseSecureUrl_extractsSecureOrFallbackUrl() throws Exception {
        assertEquals(
            "https://res.cloudinary.com/demo/image/upload/v1/sample.jpg",
            CloudinaryImageStorageProvider.parseSecureUrl("{\"secure_url\":\"https://res.cloudinary.com/demo/image/upload/v1/sample.jpg\"}")
        );
        assertEquals(
            "http://res.cloudinary.com/demo/image/upload/v1/sample.jpg",
            CloudinaryImageStorageProvider.parseSecureUrl("{\"url\":\"http://res.cloudinary.com/demo/image/upload/v1/sample.jpg\"}")
        );
    }

    @Test(expected = IOException.class)
    public void parseSecureUrl_throwsWhenMissingUrl() throws Exception {
        CloudinaryImageStorageProvider.parseSecureUrl("{\"public_id\":\"abc\"}");
    }
}
