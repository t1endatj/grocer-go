package com.example.grocergo.service;

/**
 * Nhóm ảnh nghiệp vụ được quản lý bởi {@link ImageUploadService}.
 */
public enum ImageCategory {
    SCALE("scale", 3, "Ảnh đồng hồ cân"),
    HANDOVER("handover", 3, "Ảnh bàn giao"),
    COMPLAINT("complaint", 5, "Ảnh khiếu nại"),
    REVIEW("review", 3, "Ảnh đánh giá");

    private final String folderName;
    private final int maxCount;
    private final String displayLabel;

    ImageCategory(String folderName, int maxCount, String displayLabel) {
        this.folderName = folderName;
        this.maxCount = maxCount;
        this.displayLabel = displayLabel;
    }

    public String folderName() {
        return folderName;
    }

    public int maxCount() {
        return maxCount;
    }

    public String displayLabel() {
        return displayLabel;
    }

    public static ImageCategory fromKey(String key) {
        if (key == null) return SCALE;
        for (ImageCategory value : values()) {
            if (value.name().equalsIgnoreCase(key) || value.folderName.equalsIgnoreCase(key)) {
                return value;
            }
        }
        return SCALE;
    }
}
