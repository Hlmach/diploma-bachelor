package com.musicschool.diary.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "school_lesson_types",
    uniqueConstraints = @UniqueConstraint(columnNames = {"school_id", "code"})
)
public class SchoolLessonType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "short_name", nullable = false, length = 25)
    private String shortName;

    @Column(name = "badge_color", nullable = false, length = 20)
    private String badgeColor = "primary";

    @Column(name = "icon_class", nullable = false, length = 50)
    private String iconClass = "fa-book-open";

    @Column(nullable = false)
    private Double weight = 1.0;

    @Column(name = "is_summary", nullable = false)
    private Boolean isSummary = false;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "is_default", nullable = false)
    private Boolean isDefault = true;

    public SchoolLessonType() {
    }

    public SchoolLessonType(School school, String code, String name, String shortName,
                            String badgeColor, String iconClass, Double weight,
                            Boolean isSummary, Integer sortOrder) {
        this(school, code, name, shortName, badgeColor, iconClass, weight, isSummary, sortOrder, true);
    }

    public SchoolLessonType(School school, String code, String name, String shortName,
                            String badgeColor, String iconClass, Double weight,
                            Boolean isSummary, Integer sortOrder, Boolean isDefault) {
        this.school = school;
        this.code = code;
        this.name = name;
        this.shortName = shortName;
        this.badgeColor = badgeColor;
        this.iconClass = iconClass;
        this.weight = weight;
        this.isSummary = isSummary;
        this.sortOrder = sortOrder;
        this.isActive = true;
        this.isDefault = (isDefault != null) ? isDefault : true;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public School getSchool() {
        return school;
    }

    public void setSchool(School school) {
        this.school = school;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getShortName() {
        return shortName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }

    public String getBadgeColor() {
        return badgeColor;
    }

    public void setBadgeColor(String badgeColor) {
        this.badgeColor = badgeColor;
    }

    public String getIconClass() {
        return iconClass;
    }

    public void setIconClass(String iconClass) {
        this.iconClass = iconClass;
    }

    public Double getWeight() {
        return weight;
    }

    public void setWeight(Double weight) {
        this.weight = weight;
    }

    public Boolean getIsSummary() {
        return isSummary;
    }

    public void setIsSummary(Boolean isSummary) {
        this.isSummary = isSummary;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public Boolean getIsDefault() {
        return isDefault;
    }

    public void setIsDefault(Boolean isDefault) {
        this.isDefault = isDefault;
    }
}