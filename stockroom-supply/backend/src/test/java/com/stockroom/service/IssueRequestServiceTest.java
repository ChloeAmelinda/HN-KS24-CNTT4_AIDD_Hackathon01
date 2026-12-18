package com.stockroom.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.stockroom.dto.CreateIssueRequest;
import com.stockroom.dto.MonthlyReportResponse;
import com.stockroom.exception.ApiException;
import com.stockroom.model.DeliveryType;
import com.stockroom.model.IssueRequest;
import com.stockroom.model.Material;
import com.stockroom.model.MaterialCategory;
import com.stockroom.model.QuantityIncreaseLog;
import com.stockroom.model.RequestStatus;
import com.stockroom.repository.IssueRequestRepository;
import com.stockroom.repository.MaterialRepository;
import com.stockroom.repository.QuantityIncreaseLogRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

  @Mock
  private QuantityIncreaseLogRepository quantityIncreaseLogRepository;

  private IssueRequestService service;

  @BeforeEach
  void setUp() {
    service = new IssueRequestService(
        issueRequestRepository,
        materialRepository,
        quantityIncreaseLogRepository,
        "2026-12-18");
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
    when(issueRequestRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(r));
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
    when(issueRequestRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(past));
    when(issueRequestRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(alreadyApproved));
    when(issueRequestRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.approveRequest(3L)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.approveRequest(4L)).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.approveRequest(999L)).getStatus());
  }

  @Test
  void calculateIncreaseFee_matchesAllThreeTiersAndRounding() {
    assertEquals(720000, IssueRequestService.calculateIncreaseFee(72000, 10));
    assertEquals(120000, IssueRequestService.calculateIncreaseFee(6000, 20));
    assertEquals(174000, IssueRequestService.calculateIncreaseFee(6000, 30));
    assertEquals(276000, IssueRequestService.calculateIncreaseFee(6000, 50));
    assertEquals(30258, IssueRequestService.calculateIncreaseFee(1235, 25));
  }

  @Test
  void increaseQuantity_updatesRequestLogsHistoryAndPreservesStatus() {
    Material tissue = material(5L, MaterialCategory.CLEANING, 10, 6000, 400);
    IssueRequest req = request(5L, tissue, "2026-12-23", 100, RequestStatus.APPROVED);
    when(issueRequestRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(req));
    when(materialRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(tissue));
    when(issueRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(quantityIncreaseLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    QuantityIncreaseLog savedLog = new QuantityIncreaseLog();
    savedLog.setId(1L);
    savedLog.setRequestId(5L);
    savedLog.setOldQuantity(100);
    savedLog.setNewQuantity(150);
    savedLog.setAddedQuantity(50);
    savedLog.setFee(276000);
    savedLog.setCreatedDate(LocalDate.parse("2026-12-18"));
    when(quantityIncreaseLogRepository.findByRequestIdOrderByIdAsc(5L)).thenReturn(List.of(savedLog));

    Map<String, Object> res = service.increaseQuantity(5L, 150);
    IssueRequest updated = (IssueRequest) res.get("request");
    assertEquals(150, updated.getQuantity());
    assertEquals(1, updated.getModifyCount());
    assertEquals(276000, updated.getAddedAmount());
    assertEquals(600000, updated.getBaseAmount());
    assertEquals(RequestStatus.APPROVED, updated.getStatus());
    assertEquals(276000, res.get("fee"));
    assertEquals(1, ((List<?>) res.get("history")).size());
    verify(quantityIncreaseLogRepository).save(any(QuantityIncreaseLog.class));
  }

  @Test
  void increaseQuantity_allowsExactStockAndMax60AndRejectsOverflowOrFourthAttempt() {
    Material toner = material(8L, MaterialCategory.IT, 1, 1150000, 12);
    IssueRequest req6 = request(6L, toner, "2026-12-28", 6, RequestStatus.PENDING);
    when(issueRequestRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(req6));
    when(materialRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(toner));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.increaseQuantity(6L, 13)).getStatus());
    assertEquals(6, req6.getQuantity());

    when(issueRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(quantityIncreaseLogRepository.findByRequestIdOrderByIdAsc(6L)).thenReturn(List.of());
    service.increaseQuantity(6L, 12);
    assertEquals(12, req6.getQuantity());

    Material tissue = material(5L, MaterialCategory.CLEANING, 10, 6000, 400);
    IssueRequest reqMax60 = request(15L, tissue, "2026-12-28", 100, RequestStatus.PENDING);
    when(issueRequestRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(reqMax60));
    when(materialRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(tissue));
    when(quantityIncreaseLogRepository.findByRequestIdOrderByIdAsc(15L)).thenReturn(List.of());
    service.increaseQuantity(15L, 160);
    assertEquals(160, reqMax60.getQuantity());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.increaseQuantity(15L, 221)).getStatus());

    IssueRequest req7 = request(7L, tissue, "2026-12-29", 60, RequestStatus.PENDING);
    req7.setModifyCount(3);
    when(issueRequestRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(req7));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.increaseQuantity(7L, 70)).getStatus());
  }

  @Test
  void increaseQuantity_validatesStatusDateMissingIdAndNewQuantityConstraints() {
    Material pen = material(2L, MaterialCategory.OFFICE, 10, 4000, 300);
    IssueRequest issued = request(13L, pen, "2026-12-20", 40, RequestStatus.ISSUED);
    IssueRequest past = request(3L, pen, "2026-12-17", 40, RequestStatus.PENDING);
    IssueRequest valid = request(2L, pen, "2026-12-22", 50, RequestStatus.PENDING);
    when(issueRequestRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());
    when(issueRequestRepository.findById(999L)).thenReturn(Optional.empty());
    when(issueRequestRepository.findByIdForUpdate(13L)).thenReturn(Optional.of(issued));
    when(issueRequestRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(past));
    when(issueRequestRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(valid));
    when(materialRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(pen));

    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.increaseQuantity(999L, 60)).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.getIncreaseHistory(999L)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.increaseQuantity(13L, 60)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.increaseQuantity(3L, 60)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.increaseQuantity(2L, null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.increaseQuantity(2L, 50)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.increaseQuantity(2L, 55)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.increaseQuantity(2L, 120)).getStatus());
  }

  @Test
  void calculateHandlingAndDeliveryFees_followExactRoundingMinAndThreshold() {
    assertEquals(24000, IssueRequestService.calculateHandlingFee(1234000));
    assertEquals(10000, IssueRequestService.calculateHandlingFee(420000));
    assertEquals(30000, IssueRequestService.calculateHandlingFee(1500000));
    assertEquals(0, IssueRequestService.calculateDeliveryFee(DeliveryType.PICKUP, 420000));
    assertEquals(30000, IssueRequestService.calculateDeliveryFee(DeliveryType.DOOR, 420000));
    assertEquals(30000, IssueRequestService.calculateDeliveryFee(DeliveryType.DOOR, 1499999));
    assertEquals(0, IssueRequestService.calculateDeliveryFee(DeliveryType.DOOR, 1500000));
  }

  @Test
  void issueRequest_deductsStockCalculatesFeesDefaultsPickupAndBlocksPostIssueMutations() {
    Material mouse = material(7L, MaterialCategory.IT, 1, 250000, 25);
    IssueRequest req4 = request(4L, mouse, "2026-12-21", 10, RequestStatus.APPROVED);
    when(issueRequestRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(req4));
    when(materialRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(mouse));
    when(materialRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    when(issueRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

    IssueRequest issued = service.issueRequest(4L, "DOOR");
    assertEquals(RequestStatus.ISSUED, issued.getStatus());
    assertEquals(DeliveryType.DOOR, issued.getDeliveryType());
    assertEquals(50000, issued.getHandlingFee());
    assertEquals(0, issued.getDeliveryFee());
    assertEquals(2550000, issued.getTotalAmount());
    assertEquals(LocalDate.parse("2026-12-18"), issued.getIssuedDate());
    assertEquals(15, mouse.getStockQuantity());

    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.approveRequest(4L)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.increaseQuantity(4L, 12)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.issueRequest(4L, "PICKUP")).getStatus());

    // Approved request with past neededDate still issues and null deliveryType defaults to PICKUP
    IssueRequest pastApproved = request(17L, mouse, "2026-12-11", 2, RequestStatus.APPROVED);
    when(issueRequestRepository.findByIdForUpdate(17L)).thenReturn(Optional.of(pastApproved));
    IssueRequest issuedPast = service.issueRequest(17L, null);
    assertEquals(DeliveryType.PICKUP, issuedPast.getDeliveryType());
    assertEquals(10000, issuedPast.getHandlingFee());
    assertEquals(0, issuedPast.getDeliveryFee());
    assertEquals(510000, issuedPast.getTotalAmount());
    assertEquals(13, mouse.getStockQuantity());
  }

  @Test
  void issueRequest_rejectsInsufficientStockPerCustomRuleAndInvalidInputs() {
    Material gloves = material(6L, MaterialCategory.CLEANING, 2, 18000, 30);
    IssueRequest req8 = request(8L, gloves, "2026-12-24", 40, RequestStatus.APPROVED);
    IssueRequest pending = request(2L, gloves, "2026-12-22", 10, RequestStatus.PENDING);
    when(issueRequestRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(req8));
    when(materialRepository.findByIdForUpdate(6L)).thenReturn(Optional.of(gloves));
    when(issueRequestRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(pending));
    when(issueRequestRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.issueRequest(8L, "PICKUP")).getStatus());
    assertEquals(RequestStatus.APPROVED, req8.getStatus());
    assertEquals(30, gloves.getStockQuantity());
    assertEquals(0, req8.getTotalAmount());

    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.issueRequest(8L, "EXPRESS")).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> service.issueRequest(2L, "PICKUP")).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.issueRequest(999L, null)).getStatus());
  }

  @Test
  void getMonthlyReport_groupsByThreeCategoriesExactYearAndMonth() {
    Material office = material(1L, MaterialCategory.OFFICE, 5, 72000, 150);
    Material cleaning = material(5L, MaterialCategory.CLEANING, 10, 6000, 400);
    IssueRequest rDec2026 = request(13L, office, "2026-12-02", 40, RequestStatus.ISSUED);
    rDec2026.setIssuedDate(LocalDate.parse("2026-12-02"));
    rDec2026.setTotalAmount(2937000);

    IssueRequest rDec2025 = request(20L, office, "2025-12-10", 50, RequestStatus.ISSUED);
    rDec2025.setIssuedDate(LocalDate.parse("2025-12-10"));
    rDec2025.setTotalAmount(3672000);

    IssueRequest rApproved = request(5L, cleaning, "2026-12-23", 100, RequestStatus.APPROVED);

    when(issueRequestRepository.findAllByOrderByIdAsc()).thenReturn(List.of(rDec2026, rDec2025, rApproved));

    MonthlyReportResponse report = service.getMonthlyReport("2026-12");
    assertEquals("2026-12", report.getMonth());
    assertEquals(3, report.getCategories().size());
    assertEquals(MaterialCategory.OFFICE, report.getCategories().get(0).getCategory());
    assertEquals(1, report.getCategories().get(0).getRequestCount());
    assertEquals(40, report.getCategories().get(0).getTotalQuantity());
    assertEquals(2937000L, report.getCategories().get(0).getTotalAmount());
    assertEquals(MaterialCategory.CLEANING, report.getCategories().get(1).getCategory());
    assertEquals(0, report.getCategories().get(1).getRequestCount());
    assertEquals(MaterialCategory.IT, report.getCategories().get(2).getCategory());
    assertEquals(0, report.getCategories().get(2).getRequestCount());
    assertEquals(1, report.getTotalRequests());
    assertEquals(2937000L, report.getTotalAmount());

    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.getMonthlyReport(null)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> service.getMonthlyReport("2026-13")).getStatus());
  }
}

