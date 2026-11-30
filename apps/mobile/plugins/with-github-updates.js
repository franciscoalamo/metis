const { AndroidConfig } = require("expo/config-plugins");

const REPO = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;

module.exports = function withGithubUpdates(config) {
  const repo = (process.env.METIS_UPDATE_REPO ?? "").trim();
  if (!repo) return config;
  if (!REPO.test(repo)) {
    throw new Error(`[mobile] METIS_UPDATE_REPO "${repo}" is not owner/name`);
  }
  const withRepo = { ...config, extra: { ...config.extra, updateRepo: repo } };
  return AndroidConfig.Permissions.withPermissions(withRepo, [
    "android.permission.REQUEST_INSTALL_PACKAGES",
  ]);
};
