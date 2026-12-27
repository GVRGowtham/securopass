package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.data.model.LoginIdType
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted
import io.github.gvrgowtham.securopass.data.transfer.CsvSourceFormat
import io.github.gvrgowtham.securopass.data.transfer.PasswordCsvCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordCsvCodecTest {

    @Test
    fun parsesGooglePasswordManagerCsvIncludingAndroidPackageUris() {
        val csv = """
            name,url,username,password,note
            HDFC Bank,https://netbanking.hdfcbank.com/login,+91 98765 43210,"p@ss,word""123",Primary banking
            GitHub,https://github.com/login,gowtham@example.com,gh-secret-456,"Line 1
            Line 2"
            ,android://AbCdEf12345==@com.phonepe.app/,9876543210,pin-9999,UPI app
        """.trimIndent()

        val result = PasswordCsvCodec.parseCsv(csv)
        assertEquals(CsvSourceFormat.GOOGLE, result.source)
        assertEquals(3, result.entries.size)
        assertEquals(0, result.skippedInvalidRows)

        val bank = result.entries[0]
        assertEquals("HDFC Bank", bank.title)
        assertEquals("netbanking.hdfcbank.com", bank.websiteDomain)
        assertEquals("", bank.appPackageName)
        assertEquals(LoginIdType.PHONE, bank.loginIdType)
        assertEquals("p@ss,word\"123", bank.password)
        assertEquals(VaultCategory.BANKING, bank.category)

        val gh = result.entries[1]
        assertEquals("GitHub", gh.title)
        assertEquals(LoginIdType.EMAIL, gh.loginIdType)
        assertEquals(VaultCategory.WORK, gh.category)
        assertEquals("Line 1\nLine 2", gh.notes)

        val phonePe = result.entries[2]
        assertEquals("Phonepe", phonePe.title)
        assertEquals("", phonePe.websiteDomain)
        assertEquals("com.phonepe.app", phonePe.appPackageName)
        assertEquals(LoginIdType.PHONE, phonePe.loginIdType)
        assertEquals(VaultCategory.BANKING, phonePe.category)
    }

    @Test
    fun parsesApplePasswordsCsvAndPreservesOtpAuth() {
        val csv = "\uFEFFTitle,URL,Username,Password,Notes,OTPAuth\r\n" +
            "Instagram,https://www.instagram.com/,gowtham_dev,insta#pass,Main account,otpauth://totp/Instagram:gowtham?secret=ABC\r\n" +
            "EmptyRow,https://empty.test,,,\r\n"

        val result = PasswordCsvCodec.parseCsv(csv)
        assertEquals(CsvSourceFormat.APPLE, result.source)
        assertEquals(1, result.entries.size)
        assertEquals(1, result.skippedInvalidRows)

        val ig = result.entries[0]
        assertEquals("Instagram", ig.title)
        assertEquals("instagram.com", ig.websiteDomain)
        assertEquals(LoginIdType.USERNAME, ig.loginIdType)
        assertEquals(VaultCategory.SOCIAL, ig.category)
        assertTrue(ig.notes.contains("Main account"))
        assertTrue(ig.notes.contains("2FA (OTPAuth): otpauth://totp/Instagram:gowtham?secret=ABC"))
    }

    @Test
    fun parsesBitwardenCsvAndSkipsNonLoginRows() {
        val csv = """
            folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
            ,0,login,Jira Work,Sprint board,,0,https://company.atlassian.net,dev@company.com,jira-pass,
            ,0,note,Wi-Fi Recovery,Just a secure note,,0,,,,
        """.trimIndent()

        val result = PasswordCsvCodec.parseCsv(csv)
        assertEquals(CsvSourceFormat.BITWARDEN, result.source)
        assertEquals(1, result.entries.size)
        assertEquals(1, result.skippedInvalidRows)
        assertEquals("Jira Work", result.entries[0].title)
        assertEquals(VaultCategory.WORK, result.entries[0].category)
    }

    @Test
    fun duplicateKeyMatchesSameSiteAndUsernameButDistinguishesDifferentAccounts() {
        val keyA1 = PasswordCsvCodec.duplicateKey("GitHub", "https://www.github.com/login", "", "Gowtham@Example.com")
        val keyA2 = PasswordCsvCodec.duplicateKey("GitHub Personal", "github.com", "", "gowtham@example.com")
        val keyB = PasswordCsvCodec.duplicateKey("GitHub", "github.com", "", "other@example.com")

        assertEquals(keyA1, keyA2)
        assertTrue(keyA1 != keyB)
    }

    @Test
    fun exportAndReimportRoundTripPreservesSpecialCharsAndAndroidPackages() {
        val entries = listOf(
            VaultEntryDecrypted(
                id = "1",
                title = "Bank, \"Primary\"",
                category = VaultCategory.BANKING,
                websiteDomain = "hdfcbank.com",
                appPackageName = "",
                username = "+91 98765 43210",
                loginIdType = LoginIdType.PHONE,
                password = "a,b\"c\nd",
                url = "https://hdfcbank.com/netbanking",
                notes = "Note with \"quotes\", commas\nand newline",
                isFavorite = true,
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 2L
            ),
            VaultEntryDecrypted(
                id = "2",
                title = "Swiggy",
                category = VaultCategory.LOGIN,
                websiteDomain = "",
                appPackageName = "in.swiggy.android",
                username = "9876543210",
                loginIdType = LoginIdType.PHONE,
                password = "swiggy-secret",
                url = "",
                notes = "",
                isFavorite = false,
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 2L
            )
        )

        val exported = PasswordCsvCodec.exportToCsv(entries)
        val reimported = PasswordCsvCodec.parseCsv(exported)

        assertEquals(CsvSourceFormat.GOOGLE, reimported.source)
        assertEquals(2, reimported.entries.size)

        val first = reimported.entries[0]
        assertEquals("Bank, \"Primary\"", first.title)
        assertEquals("hdfcbank.com", first.websiteDomain)
        assertEquals("a,b\"c\nd", first.password)
        assertEquals("Note with \"quotes\", commas\nand newline", first.notes)

        val second = reimported.entries[1]
        assertEquals("Swiggy", second.title)
        assertEquals("in.swiggy.android", second.appPackageName)
        assertEquals("swiggy-secret", second.password)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnrecognizedCsvHeaders() {
        PasswordCsvCodec.parseCsv("foo,bar,baz\n1,2,3\n")
    }
}
