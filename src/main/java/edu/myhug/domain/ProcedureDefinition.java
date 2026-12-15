package edu.myhug.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "ProcedureDefinitions")
@Getter
@Setter
public class ProcedureDefinition {
  // Demo institution rules. Each code names a procedure, not a category.
  public boolean isIdPhotoRequired() {
    return "cap-the-lan-dau".equals(procedureId) || "cap-lai-the".equals(procedureId);
  }

  public static boolean requiresSeniorReview(String id) {
    return java.util.Set.of("xac-nhan-vay-von", "xac-nhan-tam-hoan-nvqs", "bao-luu")
        .contains(id);
  }

  public static boolean allowsOnlineDelivery(String id) {
    return !java.util.Set.of("cap-lai-the", "cap-the-lan-dau", "tra-lai-do-nhat-duoc",
        "xac-nhan-tam-hoan-nvqs").contains(id);
  }

  public boolean isSeniorReviewRequired() {
    return requiresSeniorReview(procedureId);
  }

  public boolean isOnlineDeliveryAllowed() {
    return allowsOnlineDelivery(procedureId);
  }

  @Id
  @Column(name = "ProcedureId", length = 40)
  private String procedureId;

  @Column(name = "Title", length = 180)
  private String title;

  @Column(name = "Category", length = 80)
  private String category;

  @Column(name = "Description", length = 1200)
  private String description;

  @Column(name = "Requirements", length = 1200)
  private String requirements;

  @Column(name = "Department", length = 100)
  private String department;

  @Column(name = "ProcessingDays")
  private int processingDays;

  @Column(name = "Active")
  private boolean active;

  @Column(name = "FieldsSpec", length = 2000)
  private String fieldsSpec;
}
