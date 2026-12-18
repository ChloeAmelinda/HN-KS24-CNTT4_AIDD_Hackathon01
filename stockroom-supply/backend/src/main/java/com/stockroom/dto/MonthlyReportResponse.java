package com.stockroom.dto;

import java.util.List;

public class MonthlyReportResponse {
  private final String month;
  private final List<CategoryReportItem> categories;
  private final int totalRequests;
  private final long totalAmount;

  public MonthlyReportResponse(
      String month, List<CategoryReportItem> categories, int totalRequests, long totalAmount) {
    this.month = month;
    this.categories = categories;
    this.totalRequests = totalRequests;
    this.totalAmount = totalAmount;
  }

  public String getMonth() { return month; }
  public List<CategoryReportItem> getCategories() { return categories; }
  public int getTotalRequests() { return totalRequests; }
  public long getTotalAmount() { return totalAmount; }
}

