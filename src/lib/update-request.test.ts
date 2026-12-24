import { describe, expect, test } from "bun:test";

import { claimUpdateRequest, setUpdateRequest, subscribe } from "./update-request";

describe("update request", () => {
  test("is given out once, so a download cannot start twice", () => {
    setUpdateRequest({ open: true, install: true });
    expect(claimUpdateRequest()).toEqual({ open: true, install: true });
    expect(claimUpdateRequest()).toBeNull();
  });

  test("reaches a screen that is already open", () => {
    let calls = 0;
    const stop = subscribe(() => calls++);
    setUpdateRequest({ open: true, install: false });
    expect(calls).toBe(1);
    stop();
    claimUpdateRequest();
    expect(calls).toBe(1);
  });
});
