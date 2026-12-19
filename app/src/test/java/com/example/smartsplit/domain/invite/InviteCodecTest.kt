package com.example.smartsplit.domain.invite

import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.MemberRole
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
    }

    @Test
    fun decodeToken_corruptOrTampered_returnsNull() {
        assertNull(InviteCodec.decodeToken("SS1-not-valid-base64!!!"))
        assertNull(InviteCodec.decodeToken("INVALID"))
        assertEquals(ParsedInvite.Invalid, InviteCodec.parse("hello world not a code"))
    }
}
