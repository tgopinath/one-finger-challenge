// Copy to admin/config.js (gitignored) and fill in your Firebase web app config:
// Firebase console → Project settings → Your apps → Web app → SDK setup and configuration.
export const firebaseConfig = {
  apiKey: "YOUR_API_KEY",
  authDomain: "your-project-id.firebaseapp.com",
  projectId: "your-project-id",
  storageBucket: "your-project-id.firebasestorage.app",
  messagingSenderId: "000000000000",
  appId: "1:000000000000:web:0000000000000000000000",
};

// Region of the Cloud Functions (must match functions/src/constants.ts).
export const functionsRegion = "asia-south1";

// Optional: connect to local emulators (firebase emulators:start).
export const useEmulators = false;
