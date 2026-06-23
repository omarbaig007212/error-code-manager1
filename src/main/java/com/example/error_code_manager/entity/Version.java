package com.example.error_code_manager.entity;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "versions", indexes = {
    @Index(name = "idx_version_product", columnList = "product_id")
})
@Getter
@Setter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"product", "errorCodes"})
public class Version {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Integer versionId;

    @Column(nullable = false, length = 100)
    private String versionNumber;

    // @ManyToOne defaults to EAGER — left as default so it serializes correctly.
    @ManyToOne
    @JoinColumn(name = "product_id", nullable = false)
    @JsonIgnoreProperties("versions")
    private Product product;

    // Version owns the join table. No cascade REMOVE: deleting a Version must not
    // delete shared ErrorCode rows. Deleting a Version DOES auto-remove its own
    // join-table rows because it is the owning side.
    @ManyToMany(cascade = {CascadeType.MERGE, CascadeType.PERSIST})
    @JoinTable(
        name = "version_error_code",
        joinColumns        = @JoinColumn(name = "version_id"),
        inverseJoinColumns = @JoinColumn(name = "error_code_id", referencedColumnName = "id")
    )
    @JsonIgnoreProperties("versions")
    private List<ErrorCode> errorCodes = new ArrayList<>();

    public void addErrorCode(ErrorCode errorCode) {
        // Safe now that equals/hashCode are id-based (no recursion).
        if (!this.errorCodes.contains(errorCode)) {
            this.errorCodes.add(errorCode);
            errorCode.getVersions().add(this);
        }
    }

    public void removeErrorCode(ErrorCode errorCode) {
        this.errorCodes.remove(errorCode);
        errorCode.getVersions().remove(this);
    }
}
