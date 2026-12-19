package com.example.smartsplit.domain.invite

import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.ExpenseSplit
import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.MemberRole
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.SplitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteCodecTest {

    private val sampleGroup = Group(
        id = "g_goa123",
        name = "Goa Trip",
        baseCurrency = "INR",
        budgetMinor = 2_500_000L,
        inviteCode = "GOA26X",
        createdBy = "local_me"
    )

    private val sampleMembers = listOf(
        GroupMember("g_goa123", "local_me", "Arpit", MemberRole.ADMIN, upiId = "arpit@okicici"),
        GroupMember("g_goa123", "u_harsh", "Harsh", MemberRole.MEMBER, upiId = "harsh@ybl")
    )

    @Test
    fun encodeAndDecode_roundTrip_preservesGroupAndMembers() {
        val token = InviteCodec.encode(sampleGroup, sampleMembers)
        assertTrue(token.startsWith(InviteCodec.TOKEN_PREFIX))

        val parsed = InviteCodec.parse(token)
        assertTrue(parsed is ParsedInvite.FullInvite)
        val payload = (parsed as ParsedInvite.FullInvite).payload
        assertEquals("g_goa123", payload.groupId)
        assertEquals("Goa Trip", payload.groupName)
        assertEquals("INR", payload.baseCurrency)
        assertEquals(2_500_000L, payload.budgetMinor)
        assertEquals("GOA26X", payload.inviteCode)
        assertEquals(2, payload.members.size)
        assertEquals("Arpit", payload.members[0].displayName)
        assertEquals(MemberRole.ADMIN, payload.members[0].role)
        assertEquals("harsh@ybl", payload.members[1].upiId)
    }

    @Test
    fun parse_fullWhatsAppShareMessage_extractsInvitePayload() {
        val shareMessage = InviteCodec.buildShareMessage(sampleGroup, sampleMembers)
        val parsed = InviteCodec.parse(shareMessage)
        assertTrue(parsed is ParsedInvite.FullInvite)
        assertEquals("GOA26X", (parsed as ParsedInvite.FullInvite).payload.inviteCode)
    }

    @Test
    fun parse_shortCodeAndDeepLink_returnCodeOnly() {
        val fromShort = InviteCodec.parse("goa26x")
        assertEquals(ParsedInvite.CodeOnly("GOA26X"), fromShort)

        val fromLink = InviteCodec.parse("smartsplit://join/goa26x")
        assertEquals(ParsedInvite.CodeOnly("GOA26X"), fromLink)

        val fromLabeled = InviteCodec.parse("Join my SmartSplit group \"Goa Trip\"\nInvite code: goa26x")
        assertEquals(ParsedInvite.CodeOnly("GOA26X"), fromLabeled)
    }

    @Test
    fun syncEncodeAndDecode_preservesExpensesAndContributions() {
        val expense = Expense(
            id = "e_tea",
            groupId = "g_goa123",
            title = "Tea & Snacks",
            amountMinor = 50_000L,
            currency = "INR",
            dateMillis = 123456L,
            category = ExpenseCategory.FOOD,
            splitType = SplitType.EQUAL,
            createdBy = "u_harsh",
            updatedAt = 123999L,
            payers = listOf(ExpensePayer("e_tea", "u_harsh", 50_000L)),
            splits = listOf(
                ExpenseSplit("e_tea", "local_me", 25_000L),
                ExpenseSplit("e_tea", "u_harsh", 25_000L)
            )
        )
        val contribution = PoolContribution("pc_1", "g_goa123", "local_me", 100_000L, "INR", "Start kitty")

        val msg = InviteCodec.buildSyncMessage(sampleGroup, sampleMembers, listOf(expense), emptyList(), listOf(contribution))
        val parsed = InviteCodec.parse(msg)
        assertTrue(parsed is ParsedInvite.FullSync)
        val sync = (parsed as ParsedInvite.FullSync).payload
        assertEquals(1, sync.expenses.size)
        assertEquals("Tea & Snacks", sync.expenses.first().title)
        assertEquals(50_000L, sync.expenses.first().amountMinor)
        assertEquals(1, sync.contributions.size)
        assertEquals(100_000L, sync.contributions.first().amountMinor)
    }

    @Test
    fun decodeToken_corruptOrTampered_returnsNull() {
        assertNull(InviteCodec.decodeToken("SS1-not-valid-base64!!!"))
        assertNull(InviteCodec.decodeToken("INVALID"))
        assertEquals(ParsedInvite.Invalid, InviteCodec.parse("hello world not a code"))
    }
}
