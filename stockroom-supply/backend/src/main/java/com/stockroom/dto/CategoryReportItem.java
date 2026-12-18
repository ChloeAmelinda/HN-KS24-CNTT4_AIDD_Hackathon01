package com.stockroom.dto;

import com.stockroom.model.MaterialCategory;

public class CategoryReportItem {
  private final MaterialCategory category;
  private final int requestCount;
  private final int totalQuantity;
  private final long totalAmount;

  public CategoryReportItem(
      MaterialCategory category, int requestCount, int totalQuantity, long totalAmount) {
    this.category = category;
    this.requestCount = requestCount;
    this.totalQuantity = totalQuantity;
    this.totalAmount = totalAmount;
  }

  public MaterialCategory getCategory() { return category; }
  public int getRequestCount() { return requestCount; }
  public int getTotalQuantity() { return totalQuantity; }
  public long getTotalAmount() { return totalAmount; }
}

