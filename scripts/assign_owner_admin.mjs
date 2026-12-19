#!/usr/bin/env node
/**
 * Trusted backend utility to inspect Firebase Auth & assign OWNER + ADMIN custom claims
 * and non-destructively bind BEATUS JOHN (deeppulsejohn@gmail.com) in CIRCLE FUND.
 *
 * Usage (run outside Android build with Firebase Admin credentials):
 *   npm install firebase-admin
 *   GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json node scripts/assign_owner_admin.mjs --inspect-only
 *   GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json node scripts/assign_owner_admin.mjs
 *
 * Optional flags:
 *   --inspect-only       Inspect Firebase Auth & Firestore without writing changes
 *   --phone=+2557XXXXXXX Optionally verify linked phone identifier without creating a duplicate account
 */

import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0829362715";
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-circlefu-fff675ac-cb65-4d0d-9d8e-1fe661dc3211";
const OFFICIAL_ADMIN_EMAIL = "deeppulsejohn@gmail.com";

const args = process.argv.slice(2);
const inspectOnly = args.includes("--inspect-only");
const phoneArg = args.find((a) => a.startsWith("--phone="))?.split("=")[1]?.trim() || "";

initializeApp({
  credential: applicationDefault(),
  projectId: PROJECT_ID,
});

const auth = getAuth();
const db = getFirestore(DATABASE_ID);

async function run() {
  console.log(`Inspecting Firebase Project: ${PROJECT_ID}`);
  console.log(`Target Firestore Database: ${DATABASE_ID}`);

  let adminUser = null;
  try {
    adminUser = await auth.getUserByEmail(OFFICIAL_ADMIN_EMAIL);
    console.log("Found existing Firebase Auth user:", {
      uid: adminUser.uid,
      email: adminUser.email,
      emailVerified: adminUser.emailVerified,
      phoneNumber: adminUser.phoneNumber || "(none)",
      providers: adminUser.providerData.map((p) => p.providerId),
      customClaims: adminUser.customClaims || {},
    });
  } catch (err) {
    if (err?.code === "auth/user-not-found") {
      console.error(
        `No Firebase Auth account exists yet for ${OFFICIAL_ADMIN_EMAIL}. Sign in once via Google Sign-In in the app or create/enable the account in Firebase Console without creating duplicates.`
      );
      process.exit(1);
    }
    throw err;
  }

  if (phoneArg) {
    try {
      const phoneUser = await auth.getUserByPhoneNumber(phoneArg);
      if (phoneUser.uid !== adminUser.uid) {
        console.warn(
          `WARNING: Phone ${phoneArg} belongs to another UID (${phoneUser.uid}). Do NOT create a duplicate admin account; link the phone provider to UID ${adminUser.uid} instead.`
        );
      } else {
        console.log(`Phone ${phoneArg} already resolves to the same UID (${adminUser.uid}).`);
      }
    } catch (err) {
      if (err?.code === "auth/user-not-found") {
        console.log(`Phone ${phoneArg} is not attached to a separate Firebase Auth account.`);
      } else {
        throw err;
      }
    }
  }

  const metaRef = db.collection("group_meta").doc("circle_fund");
  const memberRef = db.collection("members").doc("member_beatus_john");
  const linkRef = db.collection("member_links").doc(adminUser.uid);

  const [metaSnap, memberSnap, linkSnap] = await Promise.all([
    metaRef.get(),
    memberRef.get(),
    linkRef.get(),
  ]);

  console.log("Existing Firestore status:", {
    groupMetaExists: metaSnap.exists,
    existingAdminUid: metaSnap.exists ? metaSnap.data()?.adminUid : null,
    memberRecordExists: memberSnap.exists,
    memberRecordRole: memberSnap.exists ? memberSnap.data()?.role : null,
    memberLinkExists: linkSnap.exists,
    memberLinkRole: linkSnap.exists ? linkSnap.data()?.role : null,
  });

  if (inspectOnly) {
    console.log("Inspect-only mode enabled; no modifications written.");
    return;
  }

  // Merge existing custom claims without deleting unrelated claims
  const nextClaims = {
    ...(adminUser.customClaims || {}),
    role: "OWNER_ADMIN",
    owner: true,
    admin: true,
    officialEmail: OFFICIAL_ADMIN_EMAIL,
  };
  await auth.setCustomUserClaims(adminUser.uid, nextClaims);
  console.log(`Assigned OWNER_ADMIN custom claims to preserved UID ${adminUser.uid}.`);

  const batch = db.batch();
  if (!linkSnap.exists) {
    batch.set(linkRef, {
      authUid: adminUser.uid,
      memberId: "member_beatus_john",
      username: "beatusjohn",
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
  } else {
    batch.update(linkRef, {
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      updatedAt: FieldValue.serverTimestamp(),
    });
  }

  if (memberSnap.exists) {
    const existingMemberUids = Array.isArray(memberSnap.data()?.memberUids)
      ? memberSnap.data().memberUids
      : [];
    const mergedMemberUids = Array.from(new Set([...existingMemberUids, adminUser.uid])).slice(0, 25);
    batch.update(memberRef, {
      authUid: adminUser.uid,
      role: "OWNER_ADMIN",
      status: "ACTIVE",
      memberUids: mergedMemberUids,
      updatedAt: FieldValue.serverTimestamp(),
    });
  }

  if (metaSnap.exists) {
    const existingMetaUids = Array.isArray(metaSnap.data()?.memberUids)
      ? metaSnap.data().memberUids
      : [];
    const mergedMetaUids = Array.from(new Set([...existingMetaUids, adminUser.uid])).slice(0, 25);
    batch.update(metaRef, {
      adminUid: adminUser.uid,
      memberUids: mergedMetaUids,
      updatedAt: FieldValue.serverTimestamp(),
    });
  }

  await batch.commit();
  console.log("Non-destructive Firestore OWNER_ADMIN binding completed.");
}

run().catch((err) => {
  console.error("Failed to assign OWNER_ADMIN:", err);
  process.exit(1);
});
