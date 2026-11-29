package com.dailyexpenses.app.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SmsParserTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    // 29 Nov 2026, 10:00 IST
    private val ts = LocalDate.of(2026, 11, 29).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()

    private fun parse(sender: String, body: String) = SmsParser.parse(sender, body, ts, zone)

    @Test fun hdfcUpiSent() {
        val p = parse("VM-HDFCBK-S", "Sent Rs.120.00\nFrom HDFC Bank A/C *4321\nTo SWIGGY\nOn 28/11/26\nRef 433212345678\nNot You?\nCall 18002586161/SMS BLOCK UPI to 7308080808")!!
        assertEquals(TxnType.DEBIT, p.type)
        assertEquals(120.0, p.amount!!, 0.001)
        assertEquals("4321", p.account)
        assertEquals("HDFC Bank", p.bank)
        assertEquals("SWIGGY", p.merchant)
        assertEquals("Food & Dining", p.category)
        assertEquals("UPI", p.mode)
    }

    @Test fun sbiUpiDebitWithoutCurrencySymbol() {
        val p = parse("AD-SBIUPI", "Dear UPI user A/C X5678 debited by 250.0 on date 28Nov26 trf to ZEPTO Refno 433298765432. If not u? call 1800111109. -SBI")!!
        assertEquals(TxnType.DEBIT, p.type)
        assertEquals(250.0, p.amount!!, 0.001)
        assertEquals("5678", p.account)
        assertEquals("SBI", p.bank)
        assertEquals("ZEPTO", p.merchant)
        assertEquals("Groceries", p.category)
    }

    @Test fun iciciDebitWithBalanceAndCreditedName() {
        val p = parse("JD-ICICIT", "ICICI Bank Acct XX901 debited for Rs 1,240.50 on 27-Nov-26; AMAZON PAY credited. UPI:433211112222. Call 18002662 for dispute. Avl Bal Rs 45,210.75")!!
        assertEquals(TxnType.DEBIT, p.type)
        assertEquals(1240.50, p.amount!!, 0.001)
        assertEquals(45210.75, p.balance!!, 0.001)
        assertEquals("901", p.account)
        assertEquals("ICICI Bank", p.bank)
        assertEquals("AMAZON PAY", p.merchant)
        assertEquals("Shopping", p.category)
    }

    @Test fun cardSpendIsDebitNotBill() {
        val p = parse("VK-HDFCBK", "Rs.2,499.00 spent on HDFC Bank Card x7788 at MYNTRA on 2026-11-26:19:22:10.Avl Lmt:Rs.1,20,000.00 Not you? Call 18002586161")!!
        assertEquals(TxnType.DEBIT, p.type)
        assertEquals(2499.0, p.amount!!, 0.001)
        assertEquals("7788", p.account)
        assertEquals("MYNTRA", p.merchant)
        assertEquals("Shopping", p.category)
        assertEquals("Card", p.mode)
    }

    @Test fun salaryCredit() {
        val p = parse("AX-AXISBK", "INR 75,000.00 credited to A/c no. XX3456 on 01-11-26 by NEFT from ACME TECHNOLOGIES PVT LTD SALARY. Avl Bal INR 1,02,345.60 -Axis Bank")!!
        assertEquals(TxnType.CREDIT, p.type)
        assertEquals(75000.0, p.amount!!, 0.001)
        assertEquals(102345.60, p.balance!!, 0.001)
        assertEquals("3456", p.account)
        assertEquals("Axis Bank", p.bank)
        assertEquals("Salary", p.category)
        assertEquals("NEFT", p.mode)
        assertEquals("ACME TECHNOLOGIES PVT LTD SALARY", p.merchant)
    }

    @Test fun upiCreditFromPerson() {
        val p = parse("BZ-KOTAKB", "Received Rs.500.00 in your Kotak Bank a/c XX1122 from RAHUL KUMAR on 28-11-26. UPI Ref 433200001111.")!!
        assertEquals(TxnType.CREDIT, p.type)
        assertEquals(500.0, p.amount!!, 0.001)
        assertEquals("1122", p.account)
        assertEquals("Kotak Bank", p.bank)
        assertEquals("RAHUL KUMAR", p.merchant)
    }

    @Test fun atmWithdrawal() {
        val p = parse("VM-SBIINB", "Rs 5000 withdrawn at SBI ATM S1BW000123 from A/c XX5678 on 25Nov26. Avl Bal Rs 12,345.00. Not you? Call 1800111109")!!
        assertEquals(TxnType.DEBIT, p.type)
        assertEquals(5000.0, p.amount!!, 0.001)
        assertEquals(12345.0, p.balance!!, 0.001)
        assertEquals("ATM", p.mode)
        assertEquals("Cash Withdrawal", p.category)
    }

    @Test fun electricityBillPaid() {
        val p = parse("VM-BESCOM", "Payment of Rs.1,850.00 towards BESCOM electricity bill for account 1234567890 is successful. Txn ID BBPS12345.")!!
        assertEquals(TxnType.BILL_PAYMENT, p.type)
        assertEquals(1850.0, p.amount!!, 0.001)
        assertEquals("Utilities", p.category)
    }

    @Test fun mobileRechargeSuccessful() {
        val p = parse("JM-JIOPAY", "Recharge of Rs 299 for Jio number 98XXXXXX10 is successful. Plan valid till 28-Dec-26.")!!
        assertEquals(TxnType.BILL_PAYMENT, p.type)
        assertEquals(299.0, p.amount!!, 0.001)
        assertEquals("Phone & Internet", p.category)
    }

    @Test fun emiDebitedIsBillPayment() {
        val p = parse("VM-HDFCBK", "Rs 12,500.00 debited from A/c XX4321 towards EMI for Loan A/c 98765 on 05-11-26. Avl Bal Rs 30,100.00")!!
        assertEquals(TxnType.BILL_PAYMENT, p.type)
        assertEquals(12500.0, p.amount!!, 0.001)
        assertEquals(30100.0, p.balance!!, 0.001)
        assertEquals("EMI & Loans", p.category)
    }

    @Test fun creditCardBillPaymentReceived() {
        val p = parse("AD-ICICIB", "Dear Customer, Payment of INR 18,450.00 has been received towards your ICICI Bank Credit Card XX9012 on 20-Nov-26. Thank you.")!!
        assertEquals(TxnType.BILL_PAYMENT, p.type)
        assertEquals(18450.0, p.amount!!, 0.001)
        assertEquals("9012", p.account)
        assertEquals("Credit Card Bill", p.category)
    }

    @Test fun creditCardStatementIsBillDue() {
        val p = parse("VM-HDFCBK", "HDFC Bank Credit Card XX7788 statement generated. Total Amt Due Rs 23,456.00, Min Amt Due Rs 1,180.00, payable by 15-12-2026.")!!
        assertEquals(TxnType.BILL_DUE, p.type)
        assertEquals(23456.0, p.amount!!, 0.001)
        assertEquals("7788", p.account)
        assertEquals(LocalDate.of(2026, 12, 15), p.dueDate)
    }

    @Test fun autopayReminderIsBillDue() {
        val p = parse("AX-AXISBK", "Rs 649.00 will be debited from your A/c XX3456 on 05-Dec-26 towards NETFLIX autopay mandate.")!!
        assertEquals(TxnType.BILL_DUE, p.type)
        assertEquals(649.0, p.amount!!, 0.001)
        assertEquals(LocalDate.of(2026, 12, 5), p.dueDate)
        assertEquals("Subscriptions", p.category)
    }

    @Test fun electricityBillDueWithoutYear() {
        val p = parse("VM-TNEBLD", "Your electricity bill of Rs 1,420 for service no 0123 is generated. Due date 10 Dec. Pay via TNEB app.")!!
        assertEquals(TxnType.BILL_DUE, p.type)
        assertEquals(1420.0, p.amount!!, 0.001)
        assertEquals(LocalDate.of(2026, 12, 10), p.dueDate)
        assertEquals("Utilities", p.category)
    }

    @Test fun balanceOnlyMessage() {
        val p = parse("VM-SBIINB", "Available balance in your A/c XX5678 is Rs 8,765.43 as on 29-11-2026 10:00. -SBI")!!
        assertEquals(TxnType.BALANCE, p.type)
        assertNull(p.amount)
        assertEquals(8765.43, p.balance!!, 0.001)
        assertEquals("5678", p.account)
        assertEquals("SBI", p.bank)
    }

    @Test fun refundCredit() {
        val p = parse("VM-HDFCBK", "Rs 799.00 credited to your A/c XX4321 on 26-11-26 towards refund from FLIPKART. Avl bal Rs 31,000.00")!!
        assertEquals(TxnType.CREDIT, p.type)
        assertEquals("Refund", p.category)
    }

    @Test fun ignoresOtp() {
        assertNull(parse("VM-HDFCBK", "OTP is 482913 for txn of Rs 5,000.00 at AMAZON on HDFC Bank card ending 7788. Valid for 5 mins. Do not share."))
    }

    @Test fun ignoresPromotion() {
        assertNull(parse("VM-HDFCBK", "Congratulations! You are pre-approved for a Personal Loan of upto Rs 5,00,000. Apply now: hdfc.bank/pl"))
    }

    @Test fun ignoresPersonalSender() {
        assertNull(parse("+919876543210", "Paid Rs 500 to you for dinner"))
    }

    @Test fun ignoresFailedTransaction() {
        assertNull(parse("VM-HDFCBK", "Transaction of Rs 1,200 at AMAZON on card XX7788 has been declined due to insufficient balance."))
    }

    @Test fun ignoresCollectRequest() {
        assertNull(parse("VM-PAYTMB", "RAMESH has requested money Rs 300 from you on Paytm. Pay now or decline."))
    }

    @Test fun sameMessageHasSameKey() {
        val body = "Sent Rs.120.00 From HDFC Bank A/C *4321 To SWIGGY On 28/11/26 Ref 433212345678"
        val a = parse("VM-HDFCBK-S", body)!!
        val b = SmsParser.parse("AD-HDFCBK", body, ts + 60_000, zone)!!
        assertEquals(a.dedupKey, b.dedupKey)
        assertNotNull(a.dedupKey)
    }
}
