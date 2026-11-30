package com.ayomancing.surfia.data.local

import com.ayomancing.surfia.data.model.AppUsage
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleKind
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import java.time.Instant
import java.time.LocalDate

/* Domain models ⇄ Room rows. Pure functions; round trips are covered by LocalMappersTest. */

fun Child.toEntity(position: Int) = ChildEntity(
    id = id,
    name = name,
    birthEpochDay = birthDate?.toEpochDay(),
    gender = gender.id,
    saviorActive = saviorActive,
    position = position,
    protectionOn = protectionOn,
    protectionSeenAt = protectionSeenAt?.toEpochMilli(),
)

fun ChildEntity.toChild() = Child(
    id = id,
    name = name,
    birthDate = birthEpochDay?.let(LocalDate::ofEpochDay),
    gender = Gender.fromId(gender),
    saviorActive = saviorActive,
    protectionOn = protectionOn,
    protectionSeenAt = protectionSeenAt?.let(Instant::ofEpochMilli),
)

fun BlockRule.toEntity() = RuleEntity(
    key = key,
    domain = domain,
    path = path,
    blocked = blocked,
    category = category?.id,
    source = source.id,
    updatedAt = updatedAt.toEpochMilli(),
    kind = kind.id,
    appName = appName,
    childId = childId,
)

fun RuleEntity.toRule() = BlockRule(
    domain = domain,
    blocked = blocked,
    category = category?.let(ContentCategory::fromId),
    source = RuleSource.fromId(source),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    path = path,
    kind = RuleKind.fromId(kind),
    appName = appName,
    childId = childId,
)

fun Incident.toEntity() = IncidentEntity(
    id = id,
    childId = childId,
    childName = childName,
    url = url,
    domain = domain,
    category = category.id,
    confidence = confidence,
    kind = kind.id,
    screenshotPath = screenshotPath,
    sourceApp = sourceApp,
    createdAt = createdAt.toEpochMilli(),
    decision = decision.id,
    siteWide = siteWide,
    sourceAppName = sourceAppName,
)

fun IncidentEntity.toIncident() = Incident(
    id = id,
    childId = childId,
    childName = childName,
    url = url,
    domain = domain,
    category = ContentCategory.fromId(category),
    confidence = confidence,
    kind = ContentKind.fromId(kind),
    screenshotPath = screenshotPath,
    sourceApp = sourceApp,
    createdAt = Instant.ofEpochMilli(createdAt),
    decision = Decision.fromId(decision),
    siteWide = siteWide,
    sourceAppName = sourceAppName,
)

fun Visit.toEntity() = VisitEntity(
    id = id,
    childId = childId,
    url = url,
    domain = domain,
    title = title,
    category = category.id,
    blocked = blocked,
    sourceApp = sourceApp,
    createdAt = createdAt.toEpochMilli(),
)

fun VisitEntity.toVisit() = Visit(
    id = id,
    childId = childId,
    url = url,
    domain = domain,
    title = title,
    category = ContentCategory.fromId(category),
    blocked = blocked,
    sourceApp = sourceApp,
    createdAt = Instant.ofEpochMilli(createdAt),
)

fun AppUsage.toEntity() = AppUsageEntity(
    id = id,
    childId = childId,
    dayEpoch = day.toEpochDay(),
    packageName = packageName,
    appName = appName,
    seconds = seconds,
    opens = opens,
    lastUsedAt = lastUsedAt.toEpochMilli(),
)

fun AppUsageEntity.toAppUsage() = AppUsage(
    childId = childId,
    day = LocalDate.ofEpochDay(dayEpoch),
    packageName = packageName,
    appName = appName,
    seconds = seconds,
    opens = opens,
    lastUsedAt = Instant.ofEpochMilli(lastUsedAt),
)
