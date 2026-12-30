'use strict';

class ConversationStore {
  constructor(options = {}) {
    this.nowFn = typeof options.nowFn === 'function' ? options.nowFn : () => Date.now();
    this.draftTtlMs = options.draftTtlMs ?? 30 * 60_000;
    this.maxSeenUpdates = options.maxSeenUpdates ?? 5000;
    this.maxSeenMessages = options.maxSeenMessages ?? 2000;

    this.seenUpdateIds = new Set();
    this.seenUpdateQueue = [];

    this.seenMessageKeys = new Set();
    this.seenMessageQueue = [];

    this.incompleteContextByChat = new Map();
  }

  hasSeenUpdate(updateId) {
    if (updateId === undefined || updateId === null) {
      return false;
    }
    if (this.seenUpdateIds.has(updateId)) {
      return true;
    }
    this.seenUpdateIds.add(updateId);
    this.seenUpdateQueue.push(updateId);
    if (this.seenUpdateQueue.length > this.maxSeenUpdates) {
      const oldest = this.seenUpdateQueue.shift();
      this.seenUpdateIds.delete(oldest);
    }
    return false;
  }

  hasSeenMessage(chatId, messageId) {
    if (messageId === undefined || messageId === null) {
      return false;
    }
    const key = `${chatId}:${messageId}`;
    if (this.seenMessageKeys.has(key)) {
      return true;
    }
    this.seenMessageKeys.add(key);
    this.seenMessageQueue.push(key);
    if (this.seenMessageQueue.length > this.maxSeenMessages) {
      const oldest = this.seenMessageQueue.shift();
      this.seenMessageKeys.delete(oldest);
    }
    return false;
  }

  pruneDrafts(now = this.nowFn()) {
    for (const [chatId, ctx] of this.incompleteContextByChat.entries()) {
      if (now - ctx.updatedAt > this.draftTtlMs) {
        this.incompleteContextByChat.delete(chatId);
      }
    }
  }

  setIncompleteContext(chatId, draft) {
    this.incompleteContextByChat.set(String(chatId), {
      ...draft,
      updatedAt: this.nowFn(),
    });
  }

  getIncompleteContext(chatId) {
    this.pruneDrafts();
    return this.incompleteContextByChat.get(String(chatId)) || null;
  }

  clearIncompleteContext(chatId) {
    this.incompleteContextByChat.delete(String(chatId));
  }

}

module.exports = {
  ConversationStore,
};
