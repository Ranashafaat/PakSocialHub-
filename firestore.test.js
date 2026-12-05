const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("notifications").where("recipientId", "==", ALICE_UID).get());
});

test("Users: public profile creation, PII isolation, and private account filtering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Alice creates her own public profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_pk",
      displayName: "Alice Khan",
      bio: "Lahore Creator",
      privateAccount: false,
      businessPage: false,
      preferredLanguage: "en",
      online: true,
      followersCount: 0,
      followingCount: 0,
      postsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice creates her owner-only private settings
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      blockedUserIds: [],
      notificationsEnabled: true,
      showOnlineStatus: true,
      allowMessagesFromEveryone: true,
      updatedAt: now,
    })
  );

  // Bob can read Alice's public profile and list public profiles
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("users").where("privateAccount", "==", false).get());

  // Bob CANNOT read Alice's private PII doc, nor modify Alice's profile displayName
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: now }));

  // Bob CANNOT list all users unfiltered (must query privateAccount == false)
  await assertFails(bobDb.collection("users").get());
});

test("Posts, Likes, Comments, and Saved posts enforce ownership and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Alice creates a public post (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set({
      authorId: ALICE_UID,
      authorName: "Alice Khan",
      authorUsername: "alice_pk",
      text: "Hello Pakistan! #PakSocialHub",
      mediaType: "TEXT",
      hashtags: ["PakSocialHub"],
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ghost field `id` or `isVerified` is rejected
  await assertFails(
    aliceDb.collection("posts").doc("post_bad").set({
      id: "post_bad",
      authorId: ALICE_UID,
      authorName: "Alice Khan",
      authorUsername: "alice_pk",
      text: "Bad",
      mediaType: "TEXT",
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob queries public posts
  await assertSucceeds(bobDb.collection("posts").where("visibility", "==", "PUBLIC").get());

  // Bob likes Alice's post and increments likesCount
  await assertSucceeds(
    bobDb.collection("likes").doc(`post_1_${BOB_UID}`).set({
      targetId: "post_1",
      targetType: "POST",
      userId: BOB_UID,
      reaction: "LIKE",
      createdAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("posts").doc("post_1").update({ likesCount: 1 }));

  // Bob cannot delete Alice's post or edit her text
  await assertFails(bobDb.collection("posts").doc("post_1").delete());
  await assertFails(bobDb.collection("posts").doc("post_1").update({ text: "Tampered", updatedAt: now }));

  // Bob can comment and save post
  await assertSucceeds(
    bobDb.collection("comments").doc("comment_1").set({
      targetId: "post_1",
      targetType: "POST",
      authorId: BOB_UID,
      authorName: "Bob",
      text: "Great post!",
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("saved").doc("post_1").set({
      userId: BOB_UID,
      postId: "post_1",
      savedAt: now,
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("saved").get());
});

test("Messaging: strict participant-based authorization protects private chats & messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_ab").set({
      chatType: "DIRECT",
      title: "",
      participantIds: [ALICE_UID, BOB_UID],
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      lastMessage: "Salam!",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: now,
      typingUserIds: [],
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice sends a message
  await assertSucceeds(
    aliceDb.collection("messages").doc("msg_1").set({
      chatId: "chat_ab",
      senderId: ALICE_UID,
      senderName: "Alice",
      participantIds: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Salam Bob!",
      readBy: [ALICE_UID],
      createdAt: now,
    })
  );

  // Bob can list his chats and messages in chat_ab, and mark readBy
  await assertSucceeds(bobDb.collection("chats").where("participantIds", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bobDb.collection("messages")
      .where("chatId", "==", "chat_ab")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("messages").doc("msg_1").update({
      readBy: [ALICE_UID, BOB_UID],
    })
  );

  // Charlie (non-participant) is strictly denied reading or writing chat_ab or msg_1
  await assertFails(charlieDb.collection("chats").doc("chat_ab").get());
  await assertFails(charlieDb.collection("messages").doc("msg_1").get());
  await assertFails(
    charlieDb.collection("messages").doc("msg_2").set({
      chatId: "chat_ab",
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      participantIds: [ALICE_UID, BOB_UID, CHARLIE_UID],
      messageType: "TEXT",
      text: "Intruder!",
      readBy: [CHARLIE_UID],
      createdAt: now,
    })
  );
});

test("Stories, Reels, Groups, Followers, Notifications, Reports", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const expires = new Date(Date.now() + 86400000);

  await assertSucceeds(
    aliceDb.collection("stories").doc("story_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      mediaType: "TEXT",
      caption: "Morning Chai",
      backgroundHex: "#4568F5",
      visibility: "PUBLIC",
      viewerIds: [],
      reactionsCount: 0,
      expiresAt: expires,
      createdAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("stories").doc("story_1").update({ viewerIds: [BOB_UID], reactionsCount: 1 }));

  await assertSucceeds(
    aliceDb.collection("reels").doc("reel_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorUsername: "alice_pk",
      caption: "Northern Areas #Travel",
      audioTitle: "Original Audio",
      hashtags: ["Travel"],
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      viewsCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").set({
      name: "Pakistan Tech Hub",
      description: "Developers & builders",
      category: "Technology",
      groupType: "GROUP",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      memberIds: [ALICE_UID],
      membersCount: 1,
      privacy: "PUBLIC",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_1").update({
      memberIds: [ALICE_UID, BOB_UID],
      membersCount: 2,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("followers").doc(`${BOB_UID}_${ALICE_UID}`).set({
      followerId: BOB_UID,
      followingId: ALICE_UID,
      followerName: "Bob",
      followingName: "Alice",
      createdAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("notifications").doc("notif_1").set({
      recipientId: ALICE_UID,
      actorId: BOB_UID,
      actorName: "Bob",
      type: "FOLLOW",
      targetId: BOB_UID,
      message: "Bob started following you",
      seen: false,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("notifications").where("recipientId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("notifications").where("recipientId", "==", ALICE_UID).get());

  await assertSucceeds(
    bobDb.collection("reports").doc("rep_1").set({
      reporterId: BOB_UID,
      targetId: "post_1",
      targetType: "POST",
      reason: "Spam",
      details: "Test report",
      status: "PENDING",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("reports").doc("rep_1").delete());
});
