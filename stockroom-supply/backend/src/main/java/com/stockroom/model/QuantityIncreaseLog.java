package com.stockroom.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(
    name = "quantity_increase_logs",
    indexes = @Index(name = "idx_quantity_increase_logs_request_id", columnList = "request_id"))
public class QuantityIncreaseLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "request_id", nullable = false)
  private Long requestId;

  @Column(name = "old_quantity", nullable = false)
  private int oldQuantity;

  @Column(name = "new_quantity", nullable = false)
  private int newQuantity;

  @Column(name = "added_quantity", nullable = false)
  private int addedQuantity;

  @Column(nullable = false)
  private int fee;

  @Column(name = "created_date", nullable = false)
  private LocalDate createdDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Long getRequestId() { return requestId; }
  public void setRequestId(Long requestId) { this.requestId = requestId; }

  public int getOldQuantity() { return oldQuantity; }
  public void setOldQuantity(int oldQuantity) { this.oldQuantity = oldQuantity; }

  public int getNewQuantity() { return newQuantity; }
  public void setNewQuantity(int newQuantity) { this.newQuantity = newQuantity; }

  public int getAddedQuantity() { return addedQuantity; }
  public void setAddedQuantity(int addedQuantity) { this.addedQuantity = addedQuantity; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getCreatedDate() { return createdDate; }
  public void setCreatedDate(LocalDate createdDate) { this.createdDate = createdDate; }
}

