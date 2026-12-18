package com.stockroom.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.stockroom.dto.CreateIssueRequest;
import com.stockroom.exception.ApiException;
import com.stockroom.model.IssueRequest;
import com.stockroom.model.Material;
import com.stockroom.model.MaterialCategory;
import com.stockroom.model.RequestStatus;
import com.stockroom.repository.IssueRequestRepository;
import com.stockroom.repository.MaterialRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class IssueRequestServiceTest {

  @Mock
  private IssueRequestRepository issueRequestRepository;

  @Mock
  private MaterialRepository materialRepository;

  private IssueRequestService service;

  @BeforeEach
  void setUp() {
    service = new IssueRequestService(issueRequestRepository, materialRepository, "2026-12-18");
  }

  private Material material(Long id, MaterialCategory category, int packSize, int unitPrice, int stock) {
    Material m = new Material();
    m.setId(id);
    m.setName("Material " + id);
    m.setCategory(category);
    m.setUnit("unit");
    m.setPackSize(packSize);
    m.setUnitPrice(unitPrice);
    m.setStockQuantity(stock);
    return m;
  }

  private IssueRequest request(Long id, Material m, String neededDate, int qty, RequestStatus status) {
    IssueRequest r = new IssueRequest();
    r.setId(id);
    r.setMaterial(m);
    r.setDepartmentName("Ke toan");
    r.setNeededDate(LocalDate.parse(neededDate));
    r.setQuantity(qty);
    r.setUnitPrice(m.getUnitPrice());
    r.setBaseAmount(qty * m.getUnitPrice());
    r.setStatus(status);
    return r;
  }

  @Test
  void createRequest_rejectsQuantityNotMultipleOfPackSize() {
    Material pen = material(2L, MaterialCategory.OFFICE, 10, 4000, 300);
    when(materialRepository.findById(2L)).thenReturn(Optional.of(pen));

    CreateIssueRequest payload = new CreateIssueRequest();
    payload.setMaterialId(2L);
    payload.setDepartmentName("Nhan su");
    payload.setNeededDate("2026-12-20");
    payload.setQuantity(25);

    ApiException ex = assertThrows(ApiException.class, () -> service.createRequest(payload));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void createRequest_allowsExactPackMultipleAndExactStock() {
    Material pen = material(2L, MaterialCategory.OFFICE, 10, 4000, 30);
    when(materialRepository.findById(2L)).thenReturn(Optional.of(pen));
    when(issueRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    CreateIssueRequest payload = new CreateIssueRequest();
    payload.setMaterialId(2L);
    payload.setDepartmentName("Nhan su");
    payload.setNeededDate("2026-12-18");
    payload.setQuantity(30);

    IssueRequest created = service.createRequest(payload);
    assertEquals(30, created.getQuantity());
    assertEquals(120000, created.getBaseAmount());
    assertEquals(RequestStatus.PENDING, created.getStatus());
  }

  @Test
  void listRequests_filtersByExactYearAndMonthCombinedWithStatus() {
    Material m = material(1L, MaterialCategory.OFFICE, 5, 72000, 150);
    IssueRequest r2026Approved = request(4L, m, "2026-12-21", 10, RequestStatus.APPROVED);
    IssueRequest r2026Pending = request(1L, m, "2026-12-18", 20, RequestStatus.PENDING);
    IssueRequest r2025Approved = request(20L, m, "2025-12-10", 50, RequestStatus.APPROVED);
    when(issueRequestRepository.findAllByOrderByIdAsc())
        .thenReturn(List.of(r2026Pending, r2026Approved, r2025Approved));

    List<IssueRequest> filtered = service.listRequests("APPROVED", "2026-12");
    assertEquals(1, filtered.size());
    assertEquals(4L, filtered.get(0).getId());
  }

  @Test
  void listRequests_rejectsInvalidMonth() {
    ApiException ex = assertThrows(ApiException.class, () -> service.listRequests(null, "2026-13"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void approveRequest_approvesPendingOnTodayWithoutChangingStock() {
    Material m = material(1L, MaterialCategory.OFFICE, 5, 72000, 5);
    IssueRequest r = request(1L, m, "2026-12-18", 20, RequestStatus.PENDING);
    when(issueRequestRepository.findById(1L)).thenReturn(Optional.of(r));
    when(issueRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    IssueRequest approved = service.approveRequest(1L);
    assertEquals(RequestStatus.APPROVED, approved.getStatus());
    assertEquals(5, m.getStockQuantity());
  }

  @Test
  void approveRequest_rejectsPastDateWrongStatusAndMissingId() {
    Material m = material(4L, MaterialCategory.CLEANING, 4, 52000, 60);
    IssueRequest past = request(3L, m, "2026-12-17", 8, RequestStatus.PENDING);
    IssueRequest alreadyApproved = request(4L, m, "2026-12-21", 10, RequestStatus.APPROVED);
    when(issueRequestRepository.findById(3L)).thenReturn(Optional.of(past));
    when(issueRequestRepository.findById(4L)).thenReturn(Optional.of(alreadyApproved));
    when(issueRequestRepository.findById(999L)).thenReturn(Optional.empty());

    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.approveRequest(3L)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.approveRequest(4L)).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.approveRequest(999L)).getStatus());
  }
}

