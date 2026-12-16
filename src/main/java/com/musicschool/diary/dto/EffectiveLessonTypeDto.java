package com.musicschool.diary.dto;

public class EffectiveLessonTypeDto {

    private final Integer id;
    private final String code;
    private final String name;
    private final String shortName;
    private final String badgeColor;
    private final String iconClass;

    private final Double schoolWeight;
    private final Double customWeight;
    private final Double weight;

    private final Boolean isSummary;
    private final Boolean isDefault;
    private final Boolean isActive;
    private final Integer sortOrder;

    private final boolean enabled;
    private final boolean customized;
    private final long sessionCount;

    public EffectiveLessonTypeDto(Integer id,
                                  String code,
                                  String name,
                                  String shortName,
                                  String badgeColor,
                                  String iconClass,
                                  Double schoolWeight,
                                  Double customWeight,
                                  Boolean isSummary,
                                  Boolean isDefault,
                                  Boolean isActive,
                                  Integer sortOrder,
                                  boolean enabled,
                                  boolean customized,
                                  long sessionCount) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.shortName = shortName;
        this.badgeColor = (badgeColor != null && !badgeColor.isBlank()) ? badgeColor : "primary";
        this.iconClass = (iconClass != null && !iconClass.isBlank()) ? iconClass : "fa-book-open";

        double normalizedSchoolWeight = (schoolWeight != null && schoolWeight > 0) ? schoolWeight : 1.0;
        Double normalizedCustomWeight = (customWeight != null && customWeight > 0) ? customWeight : null;

        this.schoolWeight = normalizedSchoolWeight;
        this.customWeight = normalizedCustomWeight;
        this.weight = (normalizedCustomWeight != null) ? normalizedCustomWeight : normalizedSchoolWeight;

        this.isSummary = Boolean.TRUE.equals(isSummary);
        this.isDefault = this.isSummary || Boolean.TRUE.equals(isDefault);
        this.isActive = Boolean.TRUE.equals(isActive);
        this.sortOrder = sortOrder != null ? sortOrder : 0;

        this.enabled = this.isSummary || (this.isActive && enabled);
        this.customized = customized;
        this.sessionCount = Math.max(0L, sessionCount);
    }

    public Integer getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getShortName() {
        return shortName;
    }

    public String getBadgeColor() {
        return badgeColor;
    }

    public String getIconClass() {
        return iconClass;
    }

    public Double getSchoolWeight() {
        return schoolWeight;
    }

    public Double getCustomWeight() {
        return customWeight;
    }

    public Double getWeight() {
        return weight;
    }

    public boolean isCustomWeightOverridden() {
        return customWeight != null && Math.abs(customWeight - schoolWeight) >= 0.0001;
    }

    public Boolean getIsSummary() {
        return isSummary;
    }

    public boolean isSummary() {
        return Boolean.TRUE.equals(isSummary);
    }

    public boolean isMandatory() {
        return Boolean.TRUE.equals(isSummary);
    }

    public Boolean getIsDefault() {
        return isDefault;
    }

    public boolean isDefaultForSchool() {
        return Boolean.TRUE.equals(isDefault);
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isCustomized() {
        return customized;
    }

    public long getSessionCount() {
        return sessionCount;
    }

    public boolean isUsedInJournal() {
        return sessionCount > 0;
    }
}