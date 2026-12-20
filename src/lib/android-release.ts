import { BRAND } from "@/lib/brand";

/** Public release metadata; technical identifiers stay stable across UI wording changes. */
export const ANDROID_RELEASE = {
  version: "3.1.0",
  shortVersion: "3.1",
  appName: BRAND.name,
  publishedAppName: BRAND.name,
  brandingUpdatePending: false,
  applicationId: "app.orion.mobile",
  apkFilename: "orion-android-3.1.0.apk",
  zipFilename: "orion-android-apk-3.1.0.zip",
  sourceFilename: "orion-android-source-3.1.0.zip",
} as const;
