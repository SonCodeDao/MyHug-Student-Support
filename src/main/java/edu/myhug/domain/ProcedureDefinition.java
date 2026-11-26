package edu.myhug.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "ProcedureDefinitions")
@Getter
@Setter
public class ProcedureDefinition {
    public boolean isAttachmentRequired() {
        return java.util.Set.of("xac-nhan", "cap-lai-the", "bao-luu", "gia-han", "phuc-khao").contains(procedureId);
    }
    @Id @Column(name = "ProcedureId", length = 40)
    private String procedureId;
    @Column(name = "Title", length = 180) private String title;
    @Column(name = "Category", length = 80) private String category;
    @Column(name = "Description", length = 1200) private String description;
    @Column(name = "Requirements", length = 1200) private String requirements;
    @Column(name = "Department", length = 100) private String department;
    @Column(name = "ProcessingDays") private int processingDays;
    @Column(name = "Active") private boolean active;
    @Column(name = "FieldsSpec", length = 2000) private String fieldsSpec;
}
