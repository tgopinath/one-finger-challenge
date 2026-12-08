/**
 * Grants (or removes) the `admin` custom claim for a user by email.
 *
 *   export GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json   # or `gcloud auth application-default login`
 *   npm run set-admin -- you@example.com --project <projectId>
 *   npm run set-admin -- you@example.com --project <projectId> --remove
 *
 * The user must have signed in once (Google) so the Auth record exists. They must sign
 * out and in again (or wait up to 1 h) for the new claim to reach their ID token.
 */
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";

async function main(): Promise<void> {
  const args = process.argv.slice(2);
  const email = args.find((a) => a.includes("@"));
  const remove = args.includes("--remove");
  const projectIdx = args.indexOf("--project");
  const projectId = projectIdx >= 0 ? args[projectIdx + 1] : process.env.GCLOUD_PROJECT;
  if (!email) {
    console.error("Usage: npm run set-admin -- <email> --project <projectId> [--remove]");
    process.exit(1);
  }
  initializeApp({ credential: applicationDefault(), ...(projectId ? { projectId } : {}) });
  const auth = getAuth();
  const user = await auth.getUserByEmail(email);
  const claims = { ...(user.customClaims ?? {}) };
  if (remove) delete claims.admin;
  else claims.admin = true;
  await auth.setCustomUserClaims(user.uid, claims);
  console.log(`${remove ? "Removed" : "Granted"} admin for ${email} (uid ${user.uid}).`);
}

main().catch((err) => {
  console.error(err instanceof Error ? err.message : err);
  process.exit(1);
});
