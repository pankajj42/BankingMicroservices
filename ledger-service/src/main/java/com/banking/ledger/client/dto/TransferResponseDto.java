package com.banking.ledger.client.dto;

public record TransferResponseDto(AccountDto fromAccount, AccountDto toAccount) {
}

