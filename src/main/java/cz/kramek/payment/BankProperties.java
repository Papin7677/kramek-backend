package cz.kramek.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The shop's bank account, as printed on the order page and encoded in the QR code. */
@ConfigurationProperties("kramek.bank")
public record BankProperties(String iban, String accountNumber, String payeeName) {}
