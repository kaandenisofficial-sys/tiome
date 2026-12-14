const assert = require('node:assert/strict');
const test = require('node:test');
const { GeoLeaseBusyError, withGeoLease } = require('../lib/geoLease');

class MemoryLock {
  constructor(value = null) {
    this.value = value;
    this.listeners = new Set();
    this.transactions = 0;
    this.listening = new Promise(resolve => { this.onListen = resolve; });
  }

  snapshot() {
    const value = this.value;
    return { val: () => value };
  }

  async transaction(update) {
    this.transactions++;
    const next = update(this.value);
    if (next === undefined) return { committed: false, snapshot: this.snapshot() };
    this.value = next;
    for (const listener of this.listeners) listener(this.snapshot());
    return { committed: true, snapshot: this.snapshot() };
  }

  on(_event, listener) {
    this.listeners.add(listener);
    listener(this.snapshot());
    this.onListen();
  }

  off(_event, listener) {
    this.listeners.delete(listener);
  }
}

test('overlapping discovery pages wait for the first page to release its lock', async () => {
  const ref = new MemoryLock();
  const operations = [];
  let finishPage;
  const firstCanFinish = new Promise(resolve => { finishPage = resolve; });
  const first = withGeoLease(ref, async () => {
    operations.push('first start');
    await firstCanFinish;
    operations.push('first finish');
    return 1;
  });
  const second = withGeoLease(ref, async () => {
    operations.push('second start');
    return 2;
  }, { waitMs: 1_000 });
  await ref.listening;
  assert.deepEqual(operations, ['first start']);
  assert.equal(ref.transactions, 2);
  finishPage();
  assert.deepEqual(await Promise.all([first, second]), [1, 2]);
  assert.deepEqual(operations, ['first start', 'first finish', 'second start']);
  assert.equal(ref.value, null);
  assert.equal(ref.listeners.size, 0);
});

test('an occupied lock still returns a bounded retry response and removes its listener', async () => {
  const owner = { owner: 'existing', until: Date.now() + 10_000 };
  const ref = new MemoryLock(owner);
  await assert.rejects(withGeoLease(ref, async () => assert.fail('did not acquire lock'), {
    waitMs: 25,
  }), GeoLeaseBusyError);
  assert.equal(ref.value, owner);
  assert.equal(ref.listeners.size, 0);
});

test('an empty listener snapshot does not spin while a competing transaction awaits acknowledgement', async () => {
  const ref = new MemoryLock();
  const transaction = ref.transaction.bind(ref);
  let pending = true;
  // Realtime Database's local listener can report null even when the transaction queue has a pending owner.
  ref.transaction = async update => {
    if (!pending) return transaction(update);
    ref.transactions++;
    return { committed: false, snapshot: { val: () => ({ owner: 'pending', until: Date.now() + 1000 }) } };
  };
  const acknowledgement = setTimeout(() => { pending = false; }, 12);
  try {
    assert.equal(await withGeoLease(ref, async () => 'loaded', { waitMs: 250 }), 'loaded');
    assert.equal(ref.transactions, 3);
    assert.equal(ref.listeners.size, 0);
  } finally {
    clearTimeout(acknowledgement);
  }
});

test('an expired lock can be acquired and a failed page releases its ownership', async () => {
  const ref = new MemoryLock({ owner: 'expired', until: Date.now() - 1 });
  await assert.rejects(withGeoLease(ref, async () => {
    assert.notEqual(ref.value.owner, 'expired');
    throw new Error('page failed');
  }), /page failed/);
  assert.equal(ref.value, null);
});
