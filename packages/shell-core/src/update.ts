import { z } from "zod";

export const DOWNLOADS_ORIGIN = "https://downloads.trymetis.email";
export const DOWNLOAD_PAGE = "https://docs.trymetis.email/guide/apps/download";
export const UPDATE_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000;

export type ShellApp = "desktop" | "mobile";

const VERSION = /^(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?$/;

export const versionSchema = z.string().trim().regex(VERSION);

export type UpdateStatus =
  | { state: "idle" }
  | { state: "checking" }
  | { state: "current"; checkedAt: number }
  | { state: "available"; version: string; checkedAt: number }
  | { state: "failed"; checkedAt: number };

export function manifestUrl(app: ShellApp): string {
  return `${DOWNLOADS_ORIGIN}/${app}/latest/version.txt`;
}

export function latestFileUrl(app: ShellApp, file: string): string {
  return `${DOWNLOADS_ORIGIN}/${app}/latest/${file}`;
}

function parts(version: string): { core: [number, number, number]; pre: string | null } | null {
  const match = VERSION.exec(version.trim());
  if (!match) return null;
  return {
    core: [Number(match[1]), Number(match[2]), Number(match[3])],
    pre: match[4] ?? null,
  };
}

export function isNewerVersion(candidate: string, current: string): boolean {
  const next = parts(candidate);
  const now = parts(current);
  if (!next || !now) return false;
  for (let index = 0; index < 3; index++) {
    const a = next.core[index] ?? 0;
    const b = now.core[index] ?? 0;
    if (a !== b) return a > b;
  }
  return next.pre === null && now.pre !== null;
}

export type Fetcher = (url: string, init: { headers: Record<string, string> }) => Promise<Response>;

export async function fetchLatestVersion(app: ShellApp, fetcher: Fetcher = fetch): Promise<string> {
  const response = await fetcher(manifestUrl(app), { headers: { Accept: "text/plain" } });
  if (!response.ok) throw new Error(`version file answered ${response.status}`);
  return versionSchema.parse(await response.text());
}

export const ANDROID_APK = "metis-suite-universal-linux-android.apk";

export const githubRepoSchema = z
  .string()
  .trim()
  .regex(/^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/);

const githubReleasesSchema = z.array(
  z.object({
    tag_name: z.string(),
    draft: z.boolean(),
    prerelease: z.boolean(),
    assets: z.array(
      z.object({
        name: z.string(),
        browser_download_url: z.string(),
        digest: z.string().nullish(),
      }),
    ),
  }),
);

export interface ApkRelease {
  version: string;
  url: string;
  sha256: string;
}

const MOBILE_TAG = "mobile-v";
const SHA256_DIGEST = /^sha256:([0-9a-f]{64})$/;

export async function fetchGithubApkRelease(
  repo: string,
  fetcher: Fetcher = fetch,
): Promise<ApkRelease | null> {
  const name = githubRepoSchema.parse(repo);
  const response = await fetcher(`https://api.github.com/repos/${name}/releases?per_page=30`, {
    headers: { Accept: "application/vnd.github+json" },
  });
  if (!response.ok) throw new Error(`GitHub releases answered ${response.status}`);
  const releases = githubReleasesSchema.parse(await response.json());
  const prefix = `/${name.toLowerCase()}/releases/download/`;
  let newest: ApkRelease | null = null;
  for (const release of releases) {
    if (release.draft || release.prerelease || !release.tag_name.startsWith(MOBILE_TAG)) continue;
    const version = release.tag_name.slice(MOBILE_TAG.length);
    if (!versionSchema.safeParse(version).success) continue;
    const asset = release.assets.find((candidate) => candidate.name === ANDROID_APK);
    const sha256 = asset?.digest ? SHA256_DIGEST.exec(asset.digest)?.[1] : undefined;
    if (!asset || !sha256) continue;
    let url: URL;
    try {
      url = new URL(asset.browser_download_url);
    } catch {
      continue;
    }
    if (url.protocol !== "https:" || url.hostname !== "github.com") continue;
    if (!url.pathname.toLowerCase().startsWith(prefix)) continue;
    if (!newest || isNewerVersion(version, newest.version)) {
      newest = { version, url: url.toString(), sha256 };
    }
  }
  return newest;
}
