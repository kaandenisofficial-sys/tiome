import { randomUUID } from 'node:crypto';
import { setTimeout as delay } from 'node:timers/promises';
import type { DataSnapshot, Reference } from 'firebase-admin/database';

export class GeoLeaseBusyError extends Error {
  readonly status = 503;

  constructor() {
    super('Retry this request');
  }
}

function waitForRelease(ref: Reference, limitMs: number): Promise<void> {
  return new Promise((resolve, reject) => {
    const finish = (error?: Error) => {
      clearTimeout(timer);
      ref.off('value', onValue);
      if (error) reject(error);
      else resolve();
    };
    const onValue = (snapshot: DataSnapshot) => {
      const lock = snapshot.val();
      if (!lock || Number(lock.until) <= Date.now()) finish();
    };
    const timer = setTimeout(finish, Math.max(1, limitMs));
    ref.on('value', onValue, finish);
  });
}

export async function withGeoLease<T>(
  ref: Reference,
  operation: () => Promise<T>,
  { waitMs = 0, holdMs = 45_000 } = {},
): Promise<T> {
  const owner = randomUUID();
  const deadline = Date.now() + waitMs;

  while (true) {
    const lock = await ref.transaction(value => {
      if (value?.owner === owner) return value;
      const now = Date.now();
      if (value && Number(value.until) > now) return undefined;
      return { owner, until: now + holdMs };
    }, undefined, false);
    if (lock.committed) break;

    const now = Date.now();
    const remaining = deadline - now;
    if (remaining <= 0) throw new GeoLeaseBusyError();
    const until = Number(lock.snapshot.val()?.until) || now;
    await waitForRelease(ref, Math.min(remaining, Math.max(1, until - now)));
    // The value listener can see an empty lock before the SDK receives a pending transaction's acknowledgement.
    const retryTime = deadline - Date.now();
    if (retryTime > 0) await delay(Math.min(retryTime, 40));
  }

  try {
    return await operation();
  } finally {
    // Keep the conditional release when the SDK starts with an empty local snapshot.
    await ref.transaction(value => !value || value.owner === owner ? null : undefined, undefined, false);
  }
}
