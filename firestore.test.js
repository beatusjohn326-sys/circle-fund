const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "beatus_uid_001";
const ADMIN_EMAIL = "deeppulsejohn@gmail.com";
const MELI_UID = "melikiadi_uid_002";
const MKAMA_UID = "mkama_uid_003";
const OUTSIDER_UID = "outsider_uid_999";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast() {
  return new Date(Date.now() - 2000);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function adminCtx() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
    role: "OWNER_ADMIN",
    owner: true,
    admin: true,
  });
}

function emailOnlyAdminCtx(uid = "email_only_uid_888") {
  return testEnv.authenticatedContext(uid, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function unverifiedSpoofAdminCtx() {
  return testEnv.authenticatedContext(OUTSIDER_UID, {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

test("Unauthenticated and outsider users cannot read or write shared collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const tsSeed = nowPast();
    await context.firestore().collection("members").doc("member_beatus_john").set({
      fullName: "BEATUS JOHN",
      username: "beatusjohn",
      phoneNumber: "+255700000001",
      role: "ADMIN",
      status: "ACTIVE",
      authUid: ADMIN_UID,
      avatarEmoji: "BJ",
      joinedDateLabel: "2026-01-01",
      inviteCode: "",
      memberUids: [ADMIN_UID],
      createdAt: tsSeed,
      updatedAt: tsSeed,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("members").get());
  await assertFails(unauthDb.collection("contributions").get());

  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(outsiderDb.collection("members").doc("member_beatus_john").get());
  await assertFails(outsiderDb.collection("members").where("memberUids", "array-contains", ADMIN_UID).get());
  await assertFails(outsiderDb.collection("members").get());

  // Spoofed email without email_verified=true must fail admin creation
  const spoofDb = unverifiedSpoofAdminCtx().firestore();
  const ts = nowPast();
  await assertFails(
    spoofDb.collection("group_meta").doc("circle_fund").set({
      groupName: "CIRCLE FUND",
      tagline: "Together We Grow.",
      adminUid: OUTSIDER_UID,
      activeCycleId: "cycle_1",
      groupStatus: "ACTIVE",
      distributionUrl: "https://example.com",
      memberUids: [OUTSIDER_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Admin can bootstrap group, create members, and non-admin cannot self-escalate role", async () => {
  const adminDb = adminCtx().firestore();
  const ts = nowPast();

  await assertSucceeds(
    adminDb.collection("group_meta").doc("circle_fund").set({
      groupName: "CIRCLE FUND",
      tagline: "Together We Grow.",
      adminUid: ADMIN_UID,
      activeCycleId: "cycle_1",
      groupStatus: "ACTIVE",
      distributionUrl: "https://ais-pre.example.app",
      memberUids: [ADMIN_UID, MELI_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.collection("members").doc("member_beatus_john").set({
      fullName: "BEATUS JOHN",
      username: "beatusjohn",
      phoneNumber: "+255700000001",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      authUid: ADMIN_UID,
      avatarEmoji: "BJ",
      joinedDateLabel: "2026-01-01",
      inviteCode: "",
      memberUids: [ADMIN_UID, MELI_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Outsider can create own PENDING_APPROVAL member_link as MEMBER
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertSucceeds(
    outsiderDb.collection("member_links").doc(OUTSIDER_UID).set({
      authUid: OUTSIDER_UID,
      memberId: "pending_outsider",
      username: "newuser",
      role: "MEMBER",
      status: "PENDING_APPROVAL",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-admin CANNOT self-escalate to ADMIN or ACTIVE
  const mkamaDb = testEnv.authenticatedContext(MKAMA_UID).firestore();
  await assertFails(
    mkamaDb.collection("member_links").doc(MKAMA_UID).set({
      authUid: MKAMA_UID,
      memberId: "member_mkama_magafu",
      username: "mkama",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    mkamaDb.collection("member_links").doc(MKAMA_UID).set({
      authUid: MKAMA_UID,
      memberId: "member_mkama_magafu",
      username: "mkama",
      role: "MEMBER",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("5-step contribution workflow enforces contributor sign, admin verify, recipient confirm, and locks completed ledger", async () => {
  const adminDb = adminCtx().firestore();
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  const mkamaDb = testEnv.authenticatedContext(MKAMA_UID).firestore();
  const ts = nowPast();

  // Seed contribution by MKAMA to MELIKIADI
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_1").set({
      cycleId: "cycle_1",
      roundId: "round_1",
      roundName: "Round 1 — MELIKIADI MIGIRO",
      contributorMemberId: "member_mkama_magafu",
      contributorUid: MKAMA_UID,
      contributorName: "MKAMA MAGAFU",
      recipientMemberId: "member_melikiadi_migiro",
      recipientUid: MELI_UID,
      recipientName: "MELIKIADI MIGIRO",
      amount: 100000,
      paymentMethod: "M-PESA",
      referenceNote: "Round 1 contribution",
      status: "PENDING_SIGNATURE",
      historicalBaseline: false,
      contributorSigned: false,
      contributorSignStatement: "",
      contributorSignatureHash: "",
      contributorSignatureStrokes: "",
      contributorSignedAtLabel: "",
      adminVerified: false,
      adminVerifierUid: "",
      adminVerifierName: "",
      adminVerifiedAtLabel: "",
      rejectionReason: "",
      recipientConfirmed: false,
      recipientConfirmerUid: "",
      recipientConfirmStatement: "",
      recipientConfirmedAtLabel: "",
      receiptCode: "CF-REC-001",
      createdByUid: ADMIN_UID,
      memberUids: [ADMIN_UID, MELI_UID, MKAMA_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Melikiadi CANNOT sign on behalf of Mkama
  await assertFails(
    meliDb.collection("contributions").doc("contrib_1").update({
      status: "SIGNED_BY_CONTRIBUTOR",
      contributorSigned: true,
      contributorSignStatement: "I confirm that I have contributed this amount.",
      contributorSignatureHash: "abc123",
      contributorSignatureStrokes: "M0,0 L10,10",
      contributorSignedAtLabel: "2026-12-12 10:00",
      updatedAt: nowPast(),
    })
  );

  // Admin CANNOT skip contributor signature and verify directly
  await assertFails(
    adminDb.collection("contributions").doc("contrib_1").update({
      status: "ADMIN_VERIFIED",
      adminVerified: true,
      adminVerifierUid: ADMIN_UID,
      adminVerifierName: "BEATUS JOHN",
      adminVerifiedAtLabel: "2026-12-12 10:05",
      rejectionReason: "",
      updatedAt: nowPast(),
    })
  );

  // Step 2: Mkama signs own contribution
  await assertSucceeds(
    mkamaDb.collection("contributions").doc("contrib_1").update({
      status: "SIGNED_BY_CONTRIBUTOR",
      contributorSigned: true,
      contributorSignStatement: "I confirm that I have contributed this amount.",
      contributorSignatureHash: "hash_mkama_1",
      contributorSignatureStrokes: "M0,0 L20,20",
      contributorSignedAtLabel: "2026-12-12 10:01",
      updatedAt: nowPast(),
    })
  );

  // Non-admin Mkama CANNOT verify own payment as admin
  await assertFails(
    mkamaDb.collection("contributions").doc("contrib_1").update({
      status: "ADMIN_VERIFIED",
      adminVerified: true,
      adminVerifierUid: MKAMA_UID,
      adminVerifierName: "MKAMA MAGAFU",
      adminVerifiedAtLabel: "2026-12-12 10:02",
      rejectionReason: "",
      updatedAt: nowPast(),
    })
  );

  // Step 3: Admin verifies payment
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_1").update({
      status: "ADMIN_VERIFIED",
      adminVerified: true,
      adminVerifierUid: ADMIN_UID,
      adminVerifierName: "BEATUS JOHN",
      adminVerifiedAtLabel: "2026-12-12 10:03",
      rejectionReason: "",
      updatedAt: nowPast(),
    })
  );

  // Admin CANNOT confirm receipt on behalf of Melikiadi
  await assertFails(
    adminDb.collection("contributions").doc("contrib_1").update({
      status: "COMPLETED",
      recipientConfirmed: true,
      recipientConfirmerUid: ADMIN_UID,
      recipientConfirmStatement: "I confirm that I have received this money.",
      recipientConfirmedAtLabel: "2026-12-12 10:04",
      updatedAt: nowPast(),
    })
  );

  // Step 4 & 5: Recipient Melikiadi confirms receipt -> COMPLETED
  await assertSucceeds(
    meliDb.collection("contributions").doc("contrib_1").update({
      status: "COMPLETED",
      recipientConfirmed: true,
      recipientConfirmerUid: MELI_UID,
      recipientConfirmStatement: "I confirm that I have received this money.",
      recipientConfirmedAtLabel: "2026-12-12 10:05",
      updatedAt: nowPast(),
    })
  );

  // COMPLETED record is immutable and cannot be modified or deleted even by Admin
  await assertFails(
    adminDb.collection("contributions").doc("contrib_1").update({
      amount: 999999,
      updatedAt: nowPast(),
    })
  );
  await assertFails(adminDb.collection("contributions").doc("contrib_1").delete());

  // Scoped member query succeeds; unfiltered query for outsider fails
  await assertSucceeds(
    meliDb.collection("contributions").where("memberUids", "array-contains", MELI_UID).get()
  );
});

test("Dev fund expenses, rules acceptance, group votes, immutable audit logs, and corrections obey RBAC", async () => {
  const adminDb = adminCtx().firestore();
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = nowPast();
  const members = [ADMIN_UID, MELI_UID, MKAMA_UID];

  // Dev Fund Expense: Admin creates, member approves, outsider blocked
  await assertSucceeds(
    adminDb.collection("dev_fund_expenses").doc("exp_1").set({
      cycleId: "cycle_1",
      amount: 25000,
      description: "Group ledger stationery",
      reason: "Official printing & stamps",
      status: "PENDING_APPROVAL",
      approvedByUids: [ADMIN_UID],
      requestedByUid: ADMIN_UID,
      requestedByName: "BEATUS JOHN",
      memberUids: members,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    outsiderDb.collection("dev_fund_expenses").doc("exp_1").update({
      approvedByUids: [ADMIN_UID, OUTSIDER_UID],
      status: "APPROVED",
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    meliDb.collection("dev_fund_expenses").doc("exp_1").update({
      approvedByUids: [ADMIN_UID, MELI_UID],
      status: "APPROVED",
      updatedAt: nowPast(),
    })
  );

  // Rules Docs: Admin creates v1, member can acknowledge without altering rule text
  await assertSucceeds(
    adminDb.collection("rules_docs").doc("rules_v1").set({
      versionNumber: 1,
      title: "Circle Fund Constitution v1",
      rulesEn: ["1. Only approved members can access the group."],
      rulesSw: ["1. Wanachama walioidhinishwa pekee."],
      acceptedMemberUids: [ADMIN_UID],
      acceptanceRecords: ["BEATUS JOHN"],
      updatedByName: "BEATUS JOHN",
      memberUids: members,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    meliDb.collection("rules_docs").doc("rules_v1").update({
      rulesEn: ["Tampered rule"],
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    meliDb.collection("rules_docs").doc("rules_v1").update({
      acceptedMemberUids: [ADMIN_UID, MELI_UID],
      acceptanceRecords: ["BEATUS JOHN", "MELIKIADI MIGIRO"],
      updatedAt: nowPast(),
    })
  );

  // Votes: Admin creates vote, member casts vote
  await assertSucceeds(
    adminDb.collection("votes").doc("vote_1").set({
      title: "Open Cycle 2?",
      description: "Confirm readiness for Cycle 2.",
      category: "NEW_CYCLE",
      status: "OPEN",
      yesUids: [],
      noUids: [],
      abstainUids: [],
      createdByUid: ADMIN_UID,
      createdByName: "BEATUS JOHN",
      memberUids: members,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    meliDb.collection("votes").doc("vote_1").update({
      yesUids: [MELI_UID],
      noUids: [],
      abstainUids: [],
      updatedAt: nowPast(),
    })
  );

  // Audit Logs & Corrections: Create succeeds, overwrite/delete fails
  await assertSucceeds(
    adminDb.collection("audit_logs").doc("audit_1").set({
      actorUid: ADMIN_UID,
      actorName: "BEATUS JOHN",
      action: "TEST_ACTION",
      entityType: "SYSTEM",
      entityId: "circle_fund",
      previousValue: "A",
      newValue: "B",
      reason: "Verification test",
      memberUids: members,
      createdAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("audit_logs").doc("audit_1").update({ reason: "Tamper" })
  );
  await assertFails(adminDb.collection("audit_logs").doc("audit_1").delete());

  await assertSucceeds(
    adminDb.collection("corrections").doc("corr_1").set({
      originalContributionId: "contrib_1",
      reason: "Typo correction linked entry",
      previousAmount: 100000,
      correctedAmount: 120000,
      createdByUid: ADMIN_UID,
      createdByName: "BEATUS JOHN",
      memberUids: members,
      createdAt: ts,
    })
  );
  await assertFails(adminDb.collection("corrections").doc("corr_1").delete());
});

test("Salted invite password hashes, owner-only member_auth_hashes, and admin-only vote/member controls obey RBAC", async () => {
  const adminDb = adminCtx().firestore();
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  const mkamaDb = testEnv.authenticatedContext(MKAMA_UID).firestore();
  const ts = nowPast();
  const members = [ADMIN_UID, MELI_UID, MKAMA_UID];

  // Admin creates invite with salted SHA-256 initial password hash (no plain text)
  const sampleHash = "a".repeat(64);
  await assertSucceeds(
    adminDb.collection("invites").doc("CF-TEST-09").set({
      memberId: "member_new_test",
      username: "newmember",
      fullName: "NEW MEMBER",
      role: "MEMBER",
      used: false,
      adminUid: ADMIN_UID,
      initialPassSalt: "0123456789abcdef0123456789abcdef",
      initialPassHash: sampleHash,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-admin CANNOT create invites or approve/create members
  await assertFails(
    meliDb.collection("invites").doc("CF-FAKE-99").set({
      memberId: "member_fake",
      username: "fakeuser",
      fullName: "FAKE USER",
      role: "MEMBER",
      used: false,
      adminUid: MELI_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    meliDb.collection("members").doc("member_fake").set({
      fullName: "FAKE USER",
      username: "fakeuser",
      phoneNumber: "+255700000099",
      role: "MEMBER",
      status: "ACTIVE",
      authUid: MELI_UID,
      avatarEmoji: "FU",
      joinedDateLabel: "2026-12-12",
      inviteCode: "",
      memberUids: members,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner-only member_auth_hashes: Melikiadi writes own hash; Admin & Mkama CANNOT read or overwrite it
  await assertSucceeds(
    meliDb.collection("member_auth_hashes").doc(MELI_UID).set({
      authUid: MELI_UID,
      passSalt: "abcdef0123456789abcdef0123456789",
      passHash: sampleHash,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(adminDb.collection("member_auth_hashes").doc(MELI_UID).get());
  await assertFails(mkamaDb.collection("member_auth_hashes").doc(MELI_UID).get());
  await assertFails(meliDb.collection("member_auth_hashes").get());

  // Votes: Admin can finalize vote status; Member CANNOT close/pass vote
  await assertSucceeds(
    adminDb.collection("votes").doc("vote_rbac").set({
      title: "Approve Budget",
      description: "Vote to pass group budget.",
      category: "DEV_FUND",
      status: "OPEN",
      yesUids: [],
      noUids: [],
      abstainUids: [],
      createdByUid: ADMIN_UID,
      createdByName: "BEATUS JOHN",
      memberUids: members,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    meliDb.collection("votes").doc("vote_rbac").update({
      status: "PASSED",
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    adminDb.collection("votes").doc("vote_rbac").update({
      status: "PASSED",
      updatedAt: nowPast(),
    })
  );
});

test("Email address alone without custom claims or active OWNER_ADMIN link cannot grant admin privileges on existing workspace", async () => {
  const ts = nowPast();
  const EXISTING_OWNER_UID = "existing_owner_uid_001";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("group_meta").doc("circle_fund").set({
      groupName: "CIRCLE FUND",
      tagline: "Together We Grow.",
      adminUid: EXISTING_OWNER_UID,
      activeCycleId: "cycle_1",
      groupStatus: "ACTIVE",
      distributionUrl: "https://ais-pre.example.app",
      memberUids: [EXISTING_OWNER_UID, MELI_UID],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("members").doc("member_beatus_john").set({
      fullName: "BEATUS JOHN",
      username: "beatusjohn",
      phoneNumber: "+255700000002",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      authUid: EXISTING_OWNER_UID,
      avatarEmoji: "BJ",
      joinedDateLabel: "2026-01-01",
      inviteCode: "",
      memberUids: [EXISTING_OWNER_UID, MELI_UID],
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Account bearing deeppulsejohn@gmail.com email ONLY (no custom claims, no active link, not group adminUid) is DENIED
  const emailOnlyDb = emailOnlyAdminCtx("rogue_email_uid").firestore();
  await assertFails(emailOnlyDb.collection("group_meta").doc("circle_fund").get());
  await assertFails(emailOnlyDb.collection("members").doc("member_beatus_john").get());
  await assertFails(
    emailOnlyDb.collection("member_links").doc("rogue_email_uid").set({
      authUid: "rogue_email_uid",
      memberId: "member_beatus_john",
      username: "beatusjohn",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Trusted backend OWNER_ADMIN claim grants access even across existing workspace without touching historical records
  const claimedDb = testEnv.authenticatedContext("claimed_owner_uid", {
    email: ADMIN_EMAIL,
    email_verified: true,
    role: "OWNER_ADMIN",
    owner: true,
    admin: true,
  }).firestore();
  await assertSucceeds(claimedDb.collection("group_meta").doc("circle_fund").get());
  await assertSucceeds(claimedDb.collection("members").doc("member_beatus_john").get());

  // Non-admin cannot self-escalate to OWNER_ADMIN
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  await assertFails(
    meliDb.collection("member_links").doc(MELI_UID).set({
      authUid: MELI_UID,
      memberId: "member_melikiadi_migiro",
      username: "melikiadi",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Step 4 Suite: All 10 admin and shared group operations succeed cleanly under strict RBAC", async () => {
  const adminDb = adminCtx().firestore();
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  const ts = nowPast();
  const baseMembers = [ADMIN_UID];

  // 1 & 2. Admin login & profile retrieval (missing doc check + initialize + read)
  await assertSucceeds(adminDb.collection("member_links").doc(ADMIN_UID).get());
  await assertSucceeds(adminDb.collection("members").doc("member_beatus_john").get());

  await assertSucceeds(
    adminDb.collection("group_meta").doc("circle_fund").set({
      groupName: "CIRCLE FUND",
      tagline: "Together We Grow.",
      adminUid: ADMIN_UID,
      activeCycleId: "cycle_1",
      groupStatus: "ACTIVE",
      distributionUrl: "https://ais-pre.example.app",
      memberUids: baseMembers,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("member_links").doc(ADMIN_UID).set({
      authUid: ADMIN_UID,
      memberId: "member_beatus_john",
      username: "beatusjohn",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("members").doc("member_beatus_john").set({
      fullName: "BEATUS JOHN",
      username: "beatusjohn",
      phoneNumber: "+255700000002",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      authUid: ADMIN_UID,
      avatarEmoji: "BJ",
      joinedDateLabel: "2026-01-01",
      inviteCode: "",
      memberUids: baseMembers,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(adminDb.collection("member_links").doc(ADMIN_UID).get());
  await assertSucceeds(adminDb.collection("members").doc("member_beatus_john").get());

  // Seed initial cycle, round, completed historical contribution, and pending contribution with empty recipientUid
  await assertSucceeds(
    adminDb.collection("cycles").doc("cycle_1").set({
      cycleNumber: 1,
      title: "Cycle 1",
      status: "ACTIVE",
      roundCount: 4,
      readinessMemberIds: [],
      notes: "Founding cycle",
      memberUids: baseMembers,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("rounds").doc("round_1").set({
      cycleId: "cycle_1",
      roundNumber: 1,
      roundName: "Round 1 — MELIKIADI MIGIRO",
      roundType: "MEMBER_PAYOUT",
      recipientMemberId: "member_melikiadi_migiro",
      recipientAuthUid: "",
      recipientName: "MELIKIADI MIGIRO",
      targetAmount: 300000,
      perMemberTarget: 100000,
      amountCollected: 300000,
      status: "COMPLETED",
      historicalBaseline: true,
      startDateLabel: "2026-01-01",
      completionDateLabel: "2026-01-15",
      notes: "Historical completed round",
      memberUids: baseMembers,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_hist_r1").set({
      cycleId: "cycle_1",
      roundId: "round_1",
      roundName: "Round 1 — MELIKIADI MIGIRO",
      contributorMemberId: "member_beatus_john",
      contributorUid: ADMIN_UID,
      contributorName: "Group Historical Record",
      recipientMemberId: "member_melikiadi_migiro",
      recipientUid: "",
      recipientName: "MELIKIADI MIGIRO",
      amount: 300000,
      paymentMethod: "HISTORICAL_RECORD",
      referenceNote: "Preserved baseline",
      status: "COMPLETED",
      historicalBaseline: true,
      contributorSigned: true,
      contributorSignStatement: "Historical acknowledged",
      contributorSignatureHash: "hist_hash_1",
      contributorSignatureStrokes: "",
      contributorSignedAtLabel: "2026-01-15",
      adminVerified: true,
      adminVerifierUid: ADMIN_UID,
      adminVerifierName: "BEATUS JOHN",
      adminVerifiedAtLabel: "2026-01-15",
      rejectionReason: "",
      recipientConfirmed: true,
      recipientConfirmerUid: ADMIN_UID,
      recipientConfirmStatement: "Historical preserved",
      recipientConfirmedAtLabel: "2026-01-15",
      receiptCode: "CF-HIST-R1",
      createdByUid: ADMIN_UID,
      memberUids: baseMembers,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 3 & 4. Admin dashboard loading & member list retrieval
  await assertSucceeds(adminDb.collection("group_meta").doc("circle_fund").get());
  await assertSucceeds(adminDb.collection("cycles").where("memberUids", "array-contains", ADMIN_UID).get());
  await assertSucceeds(adminDb.collection("rounds").where("memberUids", "array-contains", ADMIN_UID).get());
  await assertSucceeds(adminDb.collection("contributions").where("memberUids", "array-contains", ADMIN_UID).get());
  await assertSucceeds(adminDb.collection("join_requests").get());
  await assertSucceeds(adminDb.collection("members").where("memberUids", "array-contains", ADMIN_UID).get());

  // 5. Add member (member doc + invite + audit log)
  const addBatch = adminDb.batch();
  addBatch.set(adminDb.collection("members").doc("member_melikiadi_migiro"), {
    fullName: "MELIKIADI MIGIRO",
    username: "melikiadi",
    phoneNumber: "+255700000001",
    role: "MEMBER",
    status: "ACTIVE",
    authUid: "",
    avatarEmoji: "MM",
    joinedDateLabel: "2026-02-01",
    inviteCode: "CF-MELI-01",
    memberUids: baseMembers,
    createdAt: ts,
    updatedAt: ts,
  });
  addBatch.set(adminDb.collection("invites").doc("CF-MELI-01"), {
    memberId: "member_melikiadi_migiro",
    username: "melikiadi",
    fullName: "MELIKIADI MIGIRO",
    role: "MEMBER",
    used: false,
    adminUid: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  });
  addBatch.set(adminDb.collection("audit_logs").doc("audit_add_meli"), {
    actorUid: ADMIN_UID,
    actorName: "BEATUS JOHN",
    action: "MEMBER_ADDED",
    entityType: "MEMBER",
    entityId: "member_melikiadi_migiro",
    previousValue: "",
    newValue: "MELIKIADI MIGIRO (@melikiadi)",
    reason: "Admin added member",
    memberUids: baseMembers,
    createdAt: ts,
  });
  await assertSucceeds(addBatch.commit());

  // 6. Approve member (pending join request -> approveJoinRequestAndSync including missing target doc probe & contribution backfill)
  await assertSucceeds(
    meliDb.collection("join_requests").doc(MELI_UID).set({
      authUid: MELI_UID,
      fullName: "MELIKIADI MIGIRO",
      username: "melikiadi",
      phoneNumber: "+255700000001",
      inviteCode: "CF-MELI-01",
      targetMemberId: "member_melikiadi_migiro",
      status: "PENDING_APPROVAL",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    meliDb.collection("member_links").doc(MELI_UID).set({
      authUid: MELI_UID,
      memberId: "member_melikiadi_migiro",
      username: "melikiadi",
      role: "MEMBER",
      status: "PENDING_APPROVAL",
      inviteCode: "CF-MELI-01",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin creates a pending contribution for MELIKIADI before MELI_UID linked
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_pending_meli").set({
      cycleId: "cycle_1",
      roundId: "round_1",
      roundName: "Round 2 — BEATUS JOHN",
      contributorMemberId: "member_melikiadi_migiro",
      contributorUid: "",
      contributorName: "MELIKIADI MIGIRO",
      recipientMemberId: "member_beatus_john",
      recipientUid: ADMIN_UID,
      recipientName: "BEATUS JOHN",
      amount: 100000,
      paymentMethod: "BANK_TRANSFER",
      referenceNote: "Pending joiner sync test",
      status: "PENDING_SIGNATURE",
      historicalBaseline: false,
      contributorSigned: false,
      contributorSignStatement: "",
      contributorSignatureHash: "",
      contributorSignatureStrokes: "",
      contributorSignedAtLabel: "",
      adminVerified: false,
      adminVerifierUid: "",
      adminVerifierName: "",
      adminVerifiedAtLabel: "",
      rejectionReason: "",
      recipientConfirmed: false,
      recipientConfirmerUid: "",
      recipientConfirmStatement: "",
      recipientConfirmedAtLabel: "",
      receiptCode: "CF-PEND-01",
      createdByUid: ADMIN_UID,
      memberUids: baseMembers,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin approves join request and syncs all collections (including historical COMPLETED + pending contribution backfill)
  const approvedUids = [ADMIN_UID, MELI_UID];
  await assertSucceeds(adminDb.collection("members").doc("member_new_probe").get());
  const approveBatch = adminDb.batch();
  approveBatch.update(adminDb.collection("join_requests").doc(MELI_UID), {
    targetMemberId: "member_melikiadi_migiro",
    status: "APPROVED",
    updatedAt: nowPast(),
  });
  approveBatch.update(adminDb.collection("member_links").doc(MELI_UID), {
    memberId: "member_melikiadi_migiro",
    role: "MEMBER",
    status: "ACTIVE",
    updatedAt: nowPast(),
  });
  approveBatch.update(adminDb.collection("members").doc("member_melikiadi_migiro"), {
    authUid: MELI_UID,
    status: "ACTIVE",
    memberUids: approvedUids,
    updatedAt: nowPast(),
  });
  approveBatch.update(adminDb.collection("invites").doc("CF-MELI-01"), {
    used: true,
    updatedAt: nowPast(),
  });
  approveBatch.update(adminDb.collection("group_meta").doc("circle_fund"), {
    memberUids: approvedUids,
    updatedAt: nowPast(),
  });
  approveBatch.update(adminDb.collection("rounds").doc("round_1"), {
    memberUids: approvedUids,
    recipientAuthUid: MELI_UID,
    updatedAt: nowPast(),
  });
  approveBatch.update(adminDb.collection("contributions").doc("contrib_hist_r1"), {
    memberUids: approvedUids,
  });
  approveBatch.update(adminDb.collection("contributions").doc("contrib_pending_meli"), {
    memberUids: approvedUids,
    contributorUid: MELI_UID,
    updatedAt: nowPast(),
  });
  approveBatch.set(adminDb.collection("notifications").doc("notif_approved_1"), {
    title: "Member Approved",
    message: "MELIKIADI MIGIRO is now active.",
    type: "MEMBER_APPROVED",
    actorUid: ADMIN_UID,
    readByUids: [ADMIN_UID],
    memberUids: approvedUids,
    createdAt: nowPast(),
    updatedAt: nowPast(),
  });
  await assertSucceeds(approveBatch.commit());

  // 7 & 8. Create contribution + Contributor sign + Admin Verify Payment + Recipient Confirm
  await assertSucceeds(
    meliDb.collection("contributions").doc("contrib_pending_meli").update({
      status: "SIGNED_BY_CONTRIBUTOR",
      contributorSigned: true,
      contributorSignStatement: "I confirm that I have contributed this amount.",
      contributorSignatureHash: "meli_sig_hash",
      contributorSignatureStrokes: "M1,1 L8,8",
      contributorSignedAtLabel: "2026-12-12 11:00",
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_pending_meli").update({
      status: "ADMIN_VERIFIED",
      adminVerified: true,
      adminVerifierUid: ADMIN_UID,
      adminVerifierName: "BEATUS JOHN",
      adminVerifiedAtLabel: "2026-12-12 11:02",
      rejectionReason: "",
      updatedAt: nowPast(),
    })
  );

  // 9. Read notifications & mark notification read
  await assertSucceeds(
    adminDb.collection("notifications").where("memberUids", "array-contains", ADMIN_UID).get()
  );
  await assertSucceeds(
    meliDb.collection("notifications").where("memberUids", "array-contains", MELI_UID).get()
  );
  await assertSucceeds(
    meliDb.collection("notifications").doc("notif_approved_1").update({
      readByUids: [ADMIN_UID, MELI_UID],
      updatedAt: nowPast(),
    })
  );

  // 10. Update shared group information (group_meta + announcements + rules_docs)
  await assertSucceeds(
    adminDb.collection("group_meta").doc("circle_fund").update({
      distributionUrl: "https://circlefund.example.app",
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    adminDb.collection("announcements").doc("ann_shared_1").set({
      title: "Round 2 Open",
      body: "All verified members can now submit Round 2 receipts.",
      authorUid: ADMIN_UID,
      authorName: "BEATUS JOHN",
      memberUids: approvedUids,
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    meliDb.collection("group_meta").doc("circle_fund").update({
      distributionUrl: "https://hijacked.example.com",
      updatedAt: nowPast(),
    })
  );
});

test("Post-unlock startup sync reads all workspace collections for active members and isolates pending users", async () => {
  const ts = nowPast();
  const activeUids = [ADMIN_UID, MELI_UID];
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("group_meta").doc("circle_fund").set({
      groupName: "CIRCLE FUND",
      tagline: "Together We Grow.",
      adminUid: ADMIN_UID,
      activeCycleId: "cycle_1",
      groupStatus: "ACTIVE",
      distributionUrl: "https://ais-pre.example.app",
      memberUids: [MELI_UID],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("member_links").doc(MELI_UID).set({
      authUid: MELI_UID,
      memberId: "member_melikiadi_migiro",
      username: "melikiadi",
      role: "MEMBER",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("member_links").doc(OUTSIDER_UID).set({
      authUid: OUTSIDER_UID,
      memberId: "pending_outsider",
      username: "pendinguser",
      role: "MEMBER",
      status: "PENDING_APPROVAL",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("members").doc("member_melikiadi_migiro").set({
      fullName: "MELIKIADI MIGIRO",
      username: "melikiadi",
      phoneNumber: "+255700000001",
      role: "MEMBER",
      status: "ACTIVE",
      authUid: MELI_UID,
      avatarEmoji: "MM",
      joinedDateLabel: "2026-01-01",
      inviteCode: "",
      memberUids: activeUids,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // group_meta adminUid owner can still read group_meta/circle_fund cleanly
  const ownerNoMemberArrayDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(ownerNoMemberArrayDb.collection("group_meta").doc("circle_fund").get());

  // Active member startup read sequence succeeds across every ledger query
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  await assertSucceeds(meliDb.collection("member_links").doc(MELI_UID).get());
  await assertSucceeds(meliDb.collection("join_requests").doc(MELI_UID).get());
  await assertSucceeds(meliDb.collection("group_meta").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("members").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("cycles").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("rounds").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("contributions").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("dev_fund_expenses").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("rules_docs").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("votes").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("announcements").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("notifications").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("chat_messages").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("audit_logs").where("memberUids", "array-contains", MELI_UID).get());
  await assertSucceeds(meliDb.collection("corrections").where("memberUids", "array-contains", MELI_UID).get());

  // Pending user can read own link/join request only; shared ledger stays protected
  const pendingDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertSucceeds(pendingDb.collection("member_links").doc(OUTSIDER_UID).get());
  await assertSucceeds(pendingDb.collection("join_requests").doc(OUTSIDER_UID).get());
  await assertFails(pendingDb.collection("group_meta").doc("circle_fund").get());
  await assertFails(pendingDb.collection("members").get());
  await assertFails(pendingDb.collection("contributions").get());
});

test("Round 4 Group Development Fund contributions enforce Admin-only verification and completion while preserving Round 1 history", async () => {
  const adminDb = adminCtx().firestore();
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  const ts = nowPast();
  const members = [ADMIN_UID, MELI_UID, MKAMA_UID];

  // Historical Round 1 record remains intact & immutable
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_hist_round_1").set({
      cycleId: "cycle_1",
      roundId: "round_1",
      roundName: "Round 1 — MELIKIADI MIGIRO",
      contributorMemberId: "member_beatus_john",
      contributorUid: ADMIN_UID,
      contributorName: "Group Historical Record",
      recipientMemberId: "member_melikiadi_migiro",
      recipientUid: MELI_UID,
      recipientName: "MELIKIADI MIGIRO",
      amount: 300000,
      paymentMethod: "HISTORICAL_RECORD",
      referenceNote: "Round 1 historical record",
      status: "COMPLETED",
      historicalBaseline: true,
      contributorSigned: true,
      contributorSignStatement: "Historical baseline",
      contributorSignatureHash: "hist_hash",
      contributorSignatureStrokes: "",
      contributorSignedAtLabel: "2026-01-15",
      adminVerified: true,
      adminVerifierUid: ADMIN_UID,
      adminVerifierName: "BEATUS JOHN",
      adminVerifiedAtLabel: "2026-01-15",
      rejectionReason: "",
      recipientConfirmed: true,
      recipientConfirmerUid: ADMIN_UID,
      recipientConfirmStatement: "Historical baseline",
      recipientConfirmedAtLabel: "2026-01-15",
      receiptCode: "CF-HIST-R1",
      createdByUid: ADMIN_UID,
      memberUids: members,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("contributions").doc("contrib_hist_round_1").update({
      amount: 50000,
      updatedAt: nowPast(),
    })
  );

  // Round 4 Group Development Fund contribution (TSh 50,000) created for MELIKIADI MIGIRO
  // Even if recipientUid happens to match MELI_UID, recipientMemberId is group_dev_fund
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_r4_meli").set({
      cycleId: "cycle_1",
      roundId: "round_4",
      roundName: "Round 4 — GROUP DEVELOPMENT FUND",
      contributorMemberId: "member_melikiadi_migiro",
      contributorUid: MELI_UID,
      contributorName: "MELIKIADI MIGIRO",
      recipientMemberId: "group_dev_fund",
      recipientUid: MELI_UID,
      recipientName: "GROUP DEVELOPMENT FUND",
      amount: 50000,
      paymentMethod: "M-PESA",
      referenceNote: "Round 4 Dev Fund TSh 50,000",
      status: "PENDING_SIGNATURE",
      historicalBaseline: false,
      contributorSigned: false,
      contributorSignStatement: "",
      contributorSignatureHash: "",
      contributorSignatureStrokes: "",
      contributorSignedAtLabel: "",
      adminVerified: false,
      adminVerifierUid: "",
      adminVerifierName: "",
      adminVerifiedAtLabel: "",
      rejectionReason: "",
      recipientConfirmed: false,
      recipientConfirmerUid: "",
      recipientConfirmStatement: "",
      recipientConfirmedAtLabel: "",
      receiptCode: "CF-R4-MELI",
      createdByUid: ADMIN_UID,
      memberUids: members,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member signs own Round 4 payment -> PAID (SIGNED_BY_CONTRIBUTOR)
  await assertSucceeds(
    meliDb.collection("contributions").doc("contrib_r4_meli").update({
      status: "SIGNED_BY_CONTRIBUTOR",
      contributorSigned: true,
      contributorSignStatement: "I confirm my TSh 50,000 Round 4 Dev Fund payment.",
      contributorSignatureHash: "sig_r4_meli",
      contributorSignatureStrokes: "M0,0 L12,12",
      contributorSignedAtLabel: "2026-12-15 10:00",
      updatedAt: nowPast(),
    })
  );

  // Non-admin member CANNOT verify Round 4 contribution
  await assertFails(
    meliDb.collection("contributions").doc("contrib_r4_meli").update({
      status: "ADMIN_VERIFIED",
      adminVerified: true,
      adminVerifierUid: MELI_UID,
      adminVerifierName: "MELIKIADI MIGIRO",
      adminVerifiedAtLabel: "2026-12-15 10:01",
      rejectionReason: "",
      updatedAt: nowPast(),
    })
  );

  // Admin verifies Round 4 contribution -> ADMIN_VERIFIED
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_r4_meli").update({
      status: "ADMIN_VERIFIED",
      adminVerified: true,
      adminVerifierUid: ADMIN_UID,
      adminVerifierName: "BEATUS JOHN",
      adminVerifiedAtLabel: "2026-12-15 10:02",
      rejectionReason: "",
      updatedAt: nowPast(),
    })
  );

  // Non-admin member CANNOT finalize group_dev_fund receipt confirmation (even if recipientUid == MELI_UID)
  await assertFails(
    meliDb.collection("contributions").doc("contrib_r4_meli").update({
      status: "COMPLETED",
      recipientConfirmed: true,
      recipientConfirmerUid: MELI_UID,
      recipientConfirmStatement: "Attempted non-admin dev fund confirm.",
      recipientConfirmedAtLabel: "2026-12-15 10:03",
      updatedAt: nowPast(),
    })
  );

  // Only Admin can confirm & finalize Round 4 Group Development Fund ledger -> COMPLETED
  await assertSucceeds(
    adminDb.collection("contributions").doc("contrib_r4_meli").update({
      status: "COMPLETED",
      recipientConfirmed: true,
      recipientConfirmerUid: ADMIN_UID,
      recipientConfirmStatement: "Admin verified Round 4 Group Development Fund receipt.",
      recipientConfirmedAtLabel: "2026-12-15 10:04",
      updatedAt: nowPast(),
    })
  );
});

test("Chunked 16-document Initialize Group Workspace (2-doc anchor + 2x7 founding batches) under emailOnlyAdminCtx preserves security & existing data", async () => {
  const uid = "real_google_uid_beatus_01";
  const mixedCaseEmailCtx = testEnv.authenticatedContext(uid, {
    email: "DeepPulseJohn@gmail.com",
    email_verified: true,
  });
  const db = mixedCaseEmailCtx.firestore();
  const ts = nowPast();
  const memberUids = [uid];
  const today = "2026-12-17";

  // 1. Pre-check: reading empty group_meta/circle_fund & member_links/{uid}
  await assertSucceeds(db.collection("group_meta").doc("circle_fund").get());
  await assertSucceeds(db.collection("member_links").doc(uid).get());

  // 2. Phase 1 Anchor Batch (2 docs: group_meta/circle_fund + member_links/{uid})
  const anchorBatch = db.batch();
  anchorBatch.set(db.collection("group_meta").doc("circle_fund"), {
    groupName: "CIRCLE FUND",
    tagline: "Together We Grow.",
    adminUid: uid,
    activeCycleId: "cycle_1",
    groupStatus: "ACTIVE",
    distributionUrl: "https://ais-pre-g5ekvm7vslig6d2gjqvbqr-243759190812.europe-west2.run.app",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  anchorBatch.set(db.collection("member_links").doc(uid), {
    authUid: uid,
    memberId: "member_beatus_john",
    username: "beatusjohn",
    role: "OWNER_ADMIN",
    status: "ACTIVE",
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(anchorBatch.commit());

  // 3. Phase 2 Founding Batch 1 (7 docs <= MAX_RULE_SAFE_BATCH_WRITES)
  const batch1 = db.batch();
  batch1.set(db.collection("members").doc("member_beatus_john"), {
    fullName: "BEATUS JOHN",
    username: "beatusjohn",
    phoneNumber: "+255 700 000 002",
    role: "OWNER_ADMIN",
    status: "ACTIVE",
    authUid: uid,
    avatarEmoji: "BJ",
    joinedDateLabel: today,
    inviteCode: "",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch1.set(db.collection("members").doc("member_melikiadi_migiro"), {
    fullName: "MELIKIADI MIGIRO",
    username: "melikiadi",
    phoneNumber: "+255 700 000 001",
    role: "MEMBER",
    status: "ACTIVE",
    authUid: "",
    avatarEmoji: "MM",
    joinedDateLabel: today,
    inviteCode: "CF-MELI-01",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch1.set(db.collection("members").doc("member_mkama_magafu"), {
    fullName: "MKAMA MAGAFU",
    username: "mkama",
    phoneNumber: "+255 700 000 003",
    role: "MEMBER",
    status: "ACTIVE",
    authUid: "",
    avatarEmoji: "MG",
    joinedDateLabel: today,
    inviteCode: "CF-MKAMA-03",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch1.set(db.collection("invites").doc("CF-MELI-01"), {
    memberId: "member_melikiadi_migiro",
    username: "melikiadi",
    fullName: "MELIKIADI MIGIRO",
    role: "MEMBER",
    used: false,
    adminUid: uid,
    createdAt: ts,
    updatedAt: ts,
  });
  batch1.set(db.collection("invites").doc("CF-MKAMA-03"), {
    memberId: "member_mkama_magafu",
    username: "mkama",
    fullName: "MKAMA MAGAFU",
    role: "MEMBER",
    used: false,
    adminUid: uid,
    createdAt: ts,
    updatedAt: ts,
  });
  batch1.set(db.collection("cycles").doc("cycle_1"), {
    cycleNumber: 1,
    title: "Cycle 1 — Founding Cycle",
    status: "ACTIVE",
    roundCount: 4,
    readinessMemberIds: [],
    notes: "Founding 4-round Circle Fund cycle with Round 1 historical record preserved.",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch1.set(db.collection("rounds").doc("round_1"), {
    cycleId: "cycle_1",
    roundNumber: 1,
    roundName: "Round 1 — MELIKIADI MIGIRO",
    roundType: "MEMBER_PAYOUT",
    recipientMemberId: "member_melikiadi_migiro",
    recipientAuthUid: "",
    recipientName: "MELIKIADI MIGIRO",
    targetAmount: 300000,
    perMemberTarget: 100000,
    amountCollected: 300000,
    status: "COMPLETED",
    historicalBaseline: true,
    startDateLabel: today,
    completionDateLabel: today,
    notes: "Historical contribution amount recorded: TSh 300,000 (not an outstanding balance).",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch1.commit());

  // 4. Phase 2 Founding Batch 2 (7 docs <= MAX_RULE_SAFE_BATCH_WRITES)
  const batch2 = db.batch();
  batch2.set(db.collection("rounds").doc("round_2"), {
    cycleId: "cycle_1",
    roundNumber: 2,
    roundName: "Round 2 — BEATUS JOHN",
    roundType: "MEMBER_PAYOUT",
    recipientMemberId: "member_beatus_john",
    recipientAuthUid: uid,
    recipientName: "BEATUS JOHN",
    targetAmount: 300000,
    perMemberTarget: 100000,
    amountCollected: 0,
    status: "ACTIVE",
    historicalBaseline: false,
    startDateLabel: today,
    completionDateLabel: "",
    notes: "Active recipient round for BEATUS JOHN. Irregular contribution dates supported.",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch2.set(db.collection("rounds").doc("round_3"), {
    cycleId: "cycle_1",
    roundNumber: 3,
    roundName: "Round 3 — MKAMA MAGAFU",
    roundType: "MEMBER_PAYOUT",
    recipientMemberId: "member_mkama_magafu",
    recipientAuthUid: "",
    recipientName: "MKAMA MAGAFU",
    targetAmount: 300000,
    perMemberTarget: 100000,
    amountCollected: 0,
    status: "UPCOMING",
    historicalBaseline: false,
    startDateLabel: "",
    completionDateLabel: "",
    notes: "Upcoming payout round for MKAMA MAGAFU.",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch2.set(db.collection("rounds").doc("round_4"), {
    cycleId: "cycle_1",
    roundNumber: 4,
    roundName: "Round 4 — GROUP DEVELOPMENT FUND",
    roundType: "DEVELOPMENT_FUND",
    recipientMemberId: "group_dev_fund",
    recipientAuthUid: uid,
    recipientName: "GROUP DEVELOPMENT FUND",
    targetAmount: 150000,
    perMemberTarget: 50000,
    amountCollected: 0,
    status: "UPCOMING",
    historicalBaseline: false,
    startDateLabel: "",
    completionDateLabel: "",
    notes: "3 registered members x TSh 50,000 = TSh 150,000 Group Development Fund.",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch2.set(db.collection("contributions").doc("contrib_hist_round_1"), {
    cycleId: "cycle_1",
    roundId: "round_1",
    roundName: "Round 1 — MELIKIADI MIGIRO",
    contributorMemberId: "member_beatus_john",
    contributorUid: uid,
    contributorName: "Group Historical Record",
    recipientMemberId: "member_melikiadi_migiro",
    recipientUid: "",
    recipientName: "MELIKIADI MIGIRO",
    amount: 300000,
    paymentMethod: "HISTORICAL_RECORD",
    referenceNote: "Historical baseline contribution recorded by the group (TSh 300,000).",
    status: "COMPLETED",
    historicalBaseline: true,
    contributorSigned: true,
    contributorSignStatement: "Historical record acknowledged by founding group.",
    contributorSignatureHash: "a".repeat(64),
    contributorSignatureStrokes: "",
    contributorSignedAtLabel: today,
    adminVerified: true,
    adminVerifierUid: uid,
    adminVerifierName: "BEATUS JOHN",
    adminVerifiedAtLabel: today,
    rejectionReason: "",
    recipientConfirmed: true,
    recipientConfirmerUid: uid,
    recipientConfirmStatement: "Historical Round 1 completion preserved.",
    recipientConfirmedAtLabel: today,
    receiptCode: "CF-HIST-R1",
    createdByUid: uid,
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch2.set(db.collection("rules_docs").doc("rules_v1"), {
    versionNumber: 1,
    title: "Circle Fund Constitution v1",
    rulesEn: ["1. Only approved members can access the group."],
    rulesSw: ["1. Wanachama walioidhinishwa pekee."],
    acceptedMemberUids: [uid],
    acceptanceRecords: [`BEATUS JOHN (${today})`],
    updatedByName: "BEATUS JOHN",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch2.set(db.collection("announcements").doc("ann_welcome"), {
    title: "Welcome to Circle Fund",
    body: "Round 1 historical record (TSh 300,000) is preserved.",
    authorUid: uid,
    authorName: "BEATUS JOHN",
    memberUids,
    createdAt: ts,
    updatedAt: ts,
  });
  batch2.set(db.collection("audit_logs").doc("audit_init"), {
    actorUid: uid,
    actorName: "BEATUS JOHN",
    action: "WORKSPACE_INITIALIZED",
    entityType: "GROUP_META",
    entityId: "circle_fund",
    previousValue: "",
    newValue: "3 founding members, Cycle 1, Rounds 1-4, Rules v1",
    reason: "Initial Circle Fund workspace setup",
    memberUids,
    createdAt: ts,
  });
  await assertSucceeds(batch2.commit());

  // 5. Post-init & simulated app-restart admin access across every collection
  const restartedAdminDb = emailOnlyAdminCtx(uid).firestore();
  await assertSucceeds(restartedAdminDb.collection("group_meta").doc("circle_fund").get());
  await assertSucceeds(restartedAdminDb.collection("member_links").doc(uid).get());
  await assertSucceeds(restartedAdminDb.collection("cycles").doc("cycle_1").get());
  await assertSucceeds(restartedAdminDb.collection("rounds").doc("round_4").get());
  await assertSucceeds(restartedAdminDb.collection("members").doc("member_beatus_john").get());
  const scopedCols = [
    "group_meta",
    "members",
    "cycles",
    "rounds",
    "contributions",
    "dev_fund_expenses",
    "rules_docs",
    "votes",
    "announcements",
    "notifications",
    "chat_messages",
    "audit_logs",
    "corrections",
  ];
  for (const col of scopedCols) {
    await assertSucceeds(restartedAdminDb.collection(col).where("memberUids", "array-contains", uid).get());
  }

  // 6. Existing data preservation: Round 1 completed historical record & audit log remain protected
  await assertFails(
    restartedAdminDb.collection("contributions").doc("contrib_hist_round_1").update({
      amount: 1000,
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    restartedAdminDb.collection("audit_logs").doc("audit_init").update({
      reason: "Overwrite",
    })
  );

  // 7. Unauthorized account (even with deeppulsejohn@gmail.com email & no custom claims) CANNOT overwrite existing workspace
  const otherEmailDb = emailOnlyAdminCtx("different_uid_002").firestore();
  await assertFails(otherEmailDb.collection("group_meta").doc("circle_fund").get());
  await assertFails(
    otherEmailDb.collection("group_meta").doc("circle_fund").update({
      adminUid: "different_uid_002",
      updatedAt: nowPast(),
    })
  );

  // 8. Member access & role restrictions: outsider cannot read rounds/members; trusted custom-claim admin CAN
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(outsiderDb.collection("rounds").doc("round_4").get());
  await assertFails(outsiderDb.collection("members").doc("member_beatus_john").get());

  const claimedDb = testEnv.authenticatedContext("trusted_claim_uid_003", {
    email: ADMIN_EMAIL,
    email_verified: true,
    role: "OWNER_ADMIN",
    owner: true,
    admin: true,
  }).firestore();
  await assertSucceeds(claimedDb.collection("group_meta").doc("circle_fund").get());
});

test("Pre-existing pending member_links doc recovery during workspace anchor setup", async () => {
  const uid = "admin_preexisting_link_uid";
  const ts = nowPast();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("member_links").doc(uid).set({
      authUid: uid,
      memberId: `pending_${uid}`,
      username: "beatusjohn",
      role: "MEMBER",
      status: "PENDING_APPROVAL",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const adminDb = emailOnlyAdminCtx(uid).firestore();
  // Create group_meta/circle_fund first when member_links/{uid} already exists
  await assertSucceeds(
    adminDb.collection("group_meta").doc("circle_fund").set({
      groupName: "CIRCLE FUND",
      tagline: "Together We Grow.",
      adminUid: uid,
      activeCycleId: "cycle_1",
      groupStatus: "ACTIVE",
      distributionUrl: "https://ais-pre.example.app",
      memberUids: [uid],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Now isOwnerGroupAdminUid() authorizes upgrading pre-existing member_links/{uid} to OWNER_ADMIN ACTIVE
  await assertSucceeds(
    adminDb.collection("member_links").doc(uid).update({
      memberId: "member_beatus_john",
      username: "beatusjohn",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      updatedAt: nowPast(),
    })
  );
});

test("Tightened member update rules prevent tampering with rounds, expenses, votes, rules, notifications, disputes, and support chat", async () => {
  const adminDb = adminCtx().firestore();
  const meliDb = testEnv.authenticatedContext(MELI_UID).firestore();
  const mkamaDb = testEnv.authenticatedContext(MKAMA_UID).firestore();
  const ts = nowPast();
  const memberUids = [ADMIN_UID, MELI_UID, MKAMA_UID];

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("group_meta").doc("circle_fund").set({
      groupName: "CIRCLE FUND",
      tagline: "Together We Grow.",
      adminUid: ADMIN_UID,
      activeCycleId: "cycle_1",
      groupStatus: "ACTIVE",
      distributionUrl: "https://ais-pre.example.app",
      memberUids,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("member_links").doc(ADMIN_UID).set({
      authUid: ADMIN_UID, memberId: "member_beatus_john", username: "beatusjohn",
      role: "OWNER_ADMIN", status: "ACTIVE", createdAt: ts, updatedAt: ts,
    });
    await db.collection("member_links").doc(MELI_UID).set({
      authUid: MELI_UID, memberId: "member_melikiadi_migiro", username: "melikiadi",
      role: "MEMBER", status: "ACTIVE", createdAt: ts, updatedAt: ts,
    });
    await db.collection("member_links").doc(MKAMA_UID).set({
      authUid: MKAMA_UID, memberId: "member_mkama_magafu", username: "mkama",
      role: "MEMBER", status: "ACTIVE", createdAt: ts, updatedAt: ts,
    });
    await db.collection("cycles").doc("cycle_1").set({
      cycleNumber: 1, title: "Cycle 1", status: "ACTIVE", roundCount: 4,
      readinessMemberIds: ["member_beatus_john"], notes: "Official notes",
      memberUids, createdAt: ts, updatedAt: ts,
    });
    await db.collection("rounds").doc("round_2").set({
      cycleId: "cycle_1", roundNumber: 2, roundName: "Round 2 — BEATUS JOHN",
      roundType: "MEMBER_PAYOUT", recipientMemberId: "member_beatus_john",
      recipientAuthUid: ADMIN_UID, recipientName: "BEATUS JOHN",
      targetAmount: 300000, perMemberTarget: 100000, amountCollected: 100000,
      status: "ACTIVE", historicalBaseline: false, startDateLabel: "2026-12-01",
      completionDateLabel: "", notes: "Active", memberUids, createdAt: ts, updatedAt: ts,
    });
    await db.collection("rounds").doc("round_3").set({
      cycleId: "cycle_1", roundNumber: 3, roundName: "Round 3 — MKAMA MAGAFU",
      roundType: "MEMBER_PAYOUT", recipientMemberId: "member_mkama_magafu",
      recipientAuthUid: MKAMA_UID, recipientName: "MKAMA MAGAFU",
      targetAmount: 300000, perMemberTarget: 100000, amountCollected: 0,
      status: "ACTIVE", historicalBaseline: false, startDateLabel: "2026-12-01",
      completionDateLabel: "", notes: "Active", memberUids, createdAt: ts, updatedAt: ts,
    });
    await db.collection("contributions").doc("contrib_rejected").set({
      cycleId: "cycle_1", roundId: "round_2", roundName: "Round 2 — BEATUS JOHN",
      contributorMemberId: "member_melikiadi_migiro", contributorUid: MELI_UID,
      contributorName: "MELIKIADI MIGIRO", recipientMemberId: "member_beatus_john",
      recipientUid: ADMIN_UID, recipientName: "BEATUS JOHN", amount: 100000,
      paymentMethod: "M-PESA", referenceNote: "Rejected", status: "REJECTED",
      historicalBaseline: false, contributorSigned: true, contributorSignStatement: "Signed",
      contributorSignatureHash: "h1", contributorSignatureStrokes: "M0,0 L5,5",
      contributorSignedAtLabel: "2026-12-01", adminVerified: false, adminVerifierUid: ADMIN_UID,
      adminVerifierName: "BEATUS JOHN", adminVerifiedAtLabel: "2026-12-01",
      rejectionReason: "No payment received", recipientConfirmed: false,
      recipientConfirmerUid: "", recipientConfirmStatement: "", recipientConfirmedAtLabel: "",
      receiptCode: "CF-REJ-1", createdByUid: ADMIN_UID, memberUids, createdAt: ts, updatedAt: ts,
    });
    await db.collection("dev_fund_expenses").doc("exp_tight").set({
      cycleId: "cycle_1", amount: 50000, description: "Printer ink", reason: "Official receipts",
      status: "PENDING_APPROVAL", approvedByUids: [], requestedByUid: ADMIN_UID,
      requestedByName: "BEATUS JOHN", memberUids, createdAt: ts, updatedAt: ts,
    });
    await db.collection("rules_docs").doc("rules_tight").set({
      versionNumber: 1, title: "Rules v1", rulesEn: ["Rule 1"], rulesSw: ["Sheria 1"],
      acceptedMemberUids: [ADMIN_UID], acceptanceRecords: ["BEATUS JOHN"],
      updatedByName: "BEATUS JOHN", memberUids, createdAt: ts, updatedAt: ts,
    });
    await db.collection("votes").doc("vote_tight").set({
      title: "Group Vote", description: "Vote description", category: "GENERAL",
      status: "OPEN", yesUids: [ADMIN_UID], noUids: [], abstainUids: [],
      createdByUid: ADMIN_UID, createdByName: "BEATUS JOHN", memberUids, createdAt: ts, updatedAt: ts,
    });
    await db.collection("notifications").doc("notif_tight").set({
      title: "Alert", message: "Official alert", type: "ADMIN_ALERT",
      actorUid: ADMIN_UID, readByUids: [ADMIN_UID], memberUids, createdAt: ts, updatedAt: ts,
    });
  });

  // 1. Cycle: non-admin cannot alter official notes or wipe readiness list
  await assertFails(
    meliDb.collection("cycles").doc("cycle_1").update({
      notes: "Tampered", updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    meliDb.collection("cycles").doc("cycle_1").update({
      readinessMemberIds: ["member_beatus_john", "member_melikiadi_migiro"], updatedAt: nowPast(),
    })
  );

  // 2. Round: non-recipient cannot update round; recipient cannot inflate beyond cap
  await assertFails(
    meliDb.collection("rounds").doc("round_2").update({
      amountCollected: 200000, updatedAt: nowPast(),
    })
  );
  await assertFails(
    mkamaDb.collection("rounds").doc("round_3").update({
      amountCollected: 99999999, updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    mkamaDb.collection("rounds").doc("round_3").update({
      amountCollected: 100000, updatedAt: nowPast(),
    })
  );

  // 3. Contribution: disputing a REJECTED contribution is blocked
  await assertFails(
    meliDb.collection("contributions").doc("contrib_rejected").update({
      status: "DISPUTED", rejectionReason: "Try reopen", updatedAt: nowPast(),
    })
  );

  // 4. Dev fund expense: non-admin cannot approve without majority, cannot reject, cannot impersonate
  await assertFails(
    meliDb.collection("dev_fund_expenses").doc("exp_tight").update({
      approvedByUids: [MELI_UID], status: "APPROVED", updatedAt: nowPast(),
    })
  );
  await assertFails(
    meliDb.collection("dev_fund_expenses").doc("exp_tight").update({
      status: "REJECTED", updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    meliDb.collection("dev_fund_expenses").doc("exp_tight").update({
      approvedByUids: [MELI_UID], status: "PENDING_APPROVAL", updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    mkamaDb.collection("dev_fund_expenses").doc("exp_tight").update({
      approvedByUids: [MELI_UID, MKAMA_UID], status: "APPROVED", updatedAt: nowPast(),
    })
  );

  // 5. Rules doc: non-admin cannot wipe existing acceptances or alter updatedByName
  await assertFails(
    meliDb.collection("rules_docs").doc("rules_tight").update({
      acceptedMemberUids: [MELI_UID], acceptanceRecords: ["MELIKIADI"], updatedAt: nowPast(),
    })
  );
  await assertFails(
    meliDb.collection("rules_docs").doc("rules_tight").update({
      acceptedMemberUids: [ADMIN_UID, MELI_UID],
      acceptanceRecords: ["BEATUS JOHN", "MELIKIADI"],
      updatedByName: "Spoof", updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    meliDb.collection("rules_docs").doc("rules_tight").update({
      acceptedMemberUids: [ADMIN_UID, MELI_UID],
      acceptanceRecords: ["BEATUS JOHN", "MELIKIADI MIGIRO"], updatedAt: nowPast(),
    })
  );

  // 6. Votes: non-admin cannot remove another member's vote, but can cast & change own vote
  await assertFails(
    meliDb.collection("votes").doc("vote_tight").update({
      yesUids: [MELI_UID], noUids: [], abstainUids: [], updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    meliDb.collection("votes").doc("vote_tight").update({
      yesUids: [ADMIN_UID], noUids: [MELI_UID], abstainUids: [], updatedAt: nowPast(),
    })
  );

  // 7. Notifications: non-admin cannot wipe readByUids or edit message
  await assertFails(
    meliDb.collection("notifications").doc("notif_tight").update({
      readByUids: [MELI_UID], updatedAt: nowPast(),
    })
  );
  await assertFails(
    meliDb.collection("notifications").doc("notif_tight").update({
      readByUids: [ADMIN_UID, MELI_UID], message: "Edited", updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    meliDb.collection("notifications").doc("notif_tight").update({
      readByUids: [ADMIN_UID, MELI_UID], updatedAt: nowPast(),
    })
  );

  // 8. Chat messages: active member can send & read own group chat; impersonation blocked
  await assertFails(
    meliDb.collection("chat_messages").doc("chat_spoof").set({
      senderUid: ADMIN_UID, senderName: "BEATUS JOHN", text: "Fake message",
      memberUids, createdAt: ts, updatedAt: ts,
    })
  );
  await assertSucceeds(
    meliDb.collection("chat_messages").doc("chat_ok").set({
      senderUid: MELI_UID, senderName: "MELIKIADI MIGIRO", text: "Paid Round 4!",
      memberUids, createdAt: ts, updatedAt: ts,
    })
  );
  await assertSucceeds(
    mkamaDb.collection("chat_messages").where("memberUids", "array-contains", MKAMA_UID).get()
  );
});



