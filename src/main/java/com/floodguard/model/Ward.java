package com.floodguard.model;

import com.floodguard.model.contracts.Validatable;
import com.floodguard.model.enums.DataSourceType;
import com.floodguard.util.ValidationUtils;

import java.math.BigDecimal;

/**
 * Represents a BBMP municipal ward enriched with Census 2011 population and household drainage metrics.
 */
public class Ward implements Validatable {

    private int wardNum;
    private String wardName;
    private String zoneName;
    private int population;
    private Integer malePopulation;
    private Integer femalePopulation;
    private BigDecimal closedDrainPct;
    private BigDecimal openDrainPct;
    private BigDecimal noDrainPct;
    private String assemblyConstituency;
    private DataSourceType dataSource = DataSourceType.PUBLIC_DATASET;

    public Ward() {
    }

    public Ward(int wardNum, String wardName, String zoneName, int population, DataSourceType dataSource) {
        this.wardNum = wardNum;
        this.wardName = wardName;
        this.zoneName = zoneName;
        this.population = population;
        this.dataSource = dataSource;
    }

    public int getWardNum() {
        return wardNum;
    }

    public void setWardNum(int wardNum) {
        this.wardNum = wardNum;
    }

    public String getWardName() {
        return wardName;
    }

    public void setWardName(String wardName) {
        this.wardName = wardName;
    }

    public String getZoneName() {
        return zoneName;
    }

    public void setZoneName(String zoneName) {
        this.zoneName = zoneName;
    }

    public int getPopulation() {
        return population;
    }

    public void setPopulation(int population) {
        this.population = population;
    }

    public Integer getMalePopulation() {
        return malePopulation;
    }

    public void setMalePopulation(Integer malePopulation) {
        this.malePopulation = malePopulation;
    }

    public Integer getFemalePopulation() {
        return femalePopulation;
    }

    public void setFemalePopulation(Integer femalePopulation) {
        this.femalePopulation = femalePopulation;
    }

    public BigDecimal getClosedDrainPct() {
        return closedDrainPct;
    }

    public void setClosedDrainPct(BigDecimal closedDrainPct) {
        this.closedDrainPct = closedDrainPct;
    }

    public BigDecimal getOpenDrainPct() {
        return openDrainPct;
    }

    public void setOpenDrainPct(BigDecimal openDrainPct) {
        this.openDrainPct = openDrainPct;
    }

    public BigDecimal getNoDrainPct() {
        return noDrainPct;
    }

    public void setNoDrainPct(BigDecimal noDrainPct) {
        this.noDrainPct = noDrainPct;
    }

    public String getAssemblyConstituency() {
        return assemblyConstituency;
    }

    public void setAssemblyConstituency(String assemblyConstituency) {
        this.assemblyConstituency = assemblyConstituency;
    }

    public DataSourceType getDataSource() {
        return dataSource;
    }

    public void setDataSource(DataSourceType dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void validate() {
        ValidationUtils.requirePositive(wardNum, "Ward number");
        ValidationUtils.requireNonBlank(wardName, "Ward name");
        ValidationUtils.requireNonNegative(population, "Ward population");
        if (dataSource == null) {
            throw new com.floodguard.exception.ValidationException("Ward dataSource must not be null.");
        }
    }
}
