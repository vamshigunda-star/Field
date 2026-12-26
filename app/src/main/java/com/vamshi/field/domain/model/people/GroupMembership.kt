package com.vamshi.field.domain.model.people

/** One athlete in one group: a row of the group roster, in domain terms. */
data class GroupMembership(val groupId: String, val individualId: String)
