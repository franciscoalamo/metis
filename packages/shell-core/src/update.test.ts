import { describe, expect, test } from "bun:test";

import {
  ANDROID_APK,
  type Fetcher,
  fetchGithubApkRelease,
  isNewerVersion,
  versionSchema,
} from "./update";

describe("isNewerVersion", () => {
  test("compares each part as a number", () => {
    expect(isNewerVersion("0.2.0", "0.1.9")).toBe(true);
    expect(isNewerVersion("0.10.0", "0.9.0")).toBe(true);
    expect(isNewerVersion("1.0.0", "0.99.99")).toBe(true);
    expect(isNewerVersion("0.1.0", "0.1.0")).toBe(false);
    expect(isNewerVersion("0.1.0", "0.2.0")).toBe(false);
  });

  test("ranks a release above its own pre-release", () => {
    expect(isNewerVersion("0.2.0", "0.2.0-beta.1")).toBe(true);
    expect(isNewerVersion("0.2.0-beta.2", "0.2.0")).toBe(false);
  });

  test("never reports garbage as newer", () => {
    expect(isNewerVersion("latest", "0.1.0")).toBe(false);
    expect(isNewerVersion("0.2.0", "unknown")).toBe(false);
  });
});

describe("versionSchema", () => {
  test("accepts a version with its trailing newline and rejects anything else", () => {
    expect(versionSchema.parse("1.2.3\n")).toBe("1.2.3");
    expect(versionSchema.safeParse("v1.2.3").success).toBe(false);
    expect(versionSchema.safeParse("").success).toBe(false);
    expect(versionSchema.safeParse("<html>").success).toBe(false);
  });
});

const SHA = "a".repeat(64);

function release(
  tag: string,
  options: { prerelease?: boolean; digest?: string | null; url?: string } = {},
) {
  return {
    tag_name: tag,
    draft: false,
    prerelease: options.prerelease ?? false,
    assets: [
      {
        name: ANDROID_APK,
        browser_download_url:
          options.url ?? `https://github.com/owner/repo/releases/download/${tag}/${ANDROID_APK}`,
        digest: options.digest === undefined ? `sha256:${SHA}` : options.digest,
      },
    ],
  };
}

function answering(body: unknown, status = 200): Fetcher {
  return () => Promise.resolve(new Response(JSON.stringify(body), { status }));
}

async function rejects(promise: Promise<unknown>): Promise<boolean> {
  try {
    await promise;
    return false;
  } catch {
    return true;
  }
}

describe("fetchGithubApkRelease", () => {
  test("picks the newest published mobile release with an APK and its digest", async () => {
    const found = await fetchGithubApkRelease(
      "owner/repo",
      answering([
        release("app-v9.0.0"),
        release("mobile-v0.1.3", { prerelease: true }),
        release("mobile-v0.1.1"),
        release("mobile-v0.1.2"),
      ]),
    );
    expect(found).toEqual({
      version: "0.1.2",
      url: `https://github.com/owner/repo/releases/download/mobile-v0.1.2/${ANDROID_APK}`,
      sha256: SHA,
    });
  });

  test("skips releases without a digest or with a download outside the repository", async () => {
    const found = await fetchGithubApkRelease(
      "owner/repo",
      answering([
        release("mobile-v0.2.0", { digest: null }),
        release("mobile-v0.3.0", {
          url: `https://example.com/owner/repo/releases/download/x/${ANDROID_APK}`,
        }),
        release("mobile-v0.1.0"),
      ]),
    );
    expect(found?.version).toBe("0.1.0");
  });

  test("answers null when no release qualifies and throws on an error status", async () => {
    expect(await fetchGithubApkRelease("owner/repo", answering([]))).toBeNull();
    expect(await rejects(fetchGithubApkRelease("owner/repo", answering({}, 403)))).toBe(true);
  });

  test("rejects a malformed repository name", async () => {
    expect(await rejects(fetchGithubApkRelease("not a repo", answering([])))).toBe(true);
  });
});
