package com.vns.healthcare.web;

import com.vns.healthcare.domain.ChargePayStatus;
import com.vns.healthcare.entity.CustomerChargeStatus;

import java.time.LocalDate;
import java.time.YearMonth;
import java.math.BigDecimal;

public class CustomerChargeMonthView {

    private final YearMonth month;
    private final ChargePayStatus status;
    private final CustomerChargeStatus record;
    private final boolean editable;
    private BigDecimal totalAmount;

    public CustomerChargeMonthView(YearMonth month, ChargePayStatus status, CustomerChargeStatus record, LocalDate serviceStartDate) {
        this(month, status, record, serviceStartDate, BigDecimal.ZERO);
    }

    public CustomerChargeMonthView(YearMonth month, ChargePayStatus status, CustomerChargeStatus record, LocalDate serviceStartDate, BigDecimal totalAmount) {
        this.month = month;
        this.status = status;
        this.record = record;
        this.editable = serviceStartDate == null || !month.isBefore(YearMonth.from(serviceStartDate));
        this.totalAmount = totalAmount == null ? BigDecimal.ZERO : totalAmount;
    }

    public YearMonth getMonth() {
        return month;
    }

    public int getMonthValue() {
        return month.getMonthValue();
    }

    public int getYear() {
        return month.getYear();
    }

    public String getLabel() {
        return month.getMonth().name().substring(0, 1)
                + month.getMonth().name().substring(1).toLowerCase();
    }

    public ChargePayStatus getStatus() {
        return status;
    }

    public CustomerChargeStatus getRecord() {
        return record;
    }

    public boolean isPaid() {
        return status == ChargePayStatus.PAID;
    }

    public boolean isInProgress() {
        return status == ChargePayStatus.IN_PROGRESS;
    }

    public boolean isUnpaid() {
        return status == ChargePayStatus.UNPAID;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount == null ? BigDecimal.ZERO : totalAmount;
    }

    public BigDecimal getBalanceAmount() {
        if (record != null && record.getBalanceAmount() != null) {
            BigDecimal receivedAmount = record.getReceivedAmount() == null ? BigDecimal.ZERO : record.getReceivedAmount();
            BigDecimal persistedBalance = record.getBalanceAmount();
            BigDecimal recalculatedBalance = totalAmount.subtract(receivedAmount);
            if (persistedBalance.compareTo(recalculatedBalance) == 0) {
                return persistedBalance;
            }
        }
        BigDecimal receivedAmount = record != null && record.getReceivedAmount() != null
                ? record.getReceivedAmount()
                : BigDecimal.ZERO;
        BigDecimal balance = totalAmount.subtract(receivedAmount);
        return balance.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : balance;
    }

    public boolean isEditable() {
        return editable;
    }
}
