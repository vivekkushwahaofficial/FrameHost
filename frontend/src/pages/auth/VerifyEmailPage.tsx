import { useEffect, useState } from "react";
import { verifyEmail } from "../../services/api/authApi";

type VerificationState = "LOADING" | "SUCCESS" | "ERROR";

export default function VerifyEmailPage() {
  // Read the verification token from the URL.
  const token = new URLSearchParams(window.location.search).get("token");

  // Initialize state based on whether a token exists.
  const [state, setState] = useState<VerificationState>(() =>
    token ? "LOADING" : "ERROR",
  );

  // Initialize the appropriate status message.
  const [message, setMessage] = useState(() =>
    token
      ? "Verifying your email address..."
      : "Verification link is missing its token.",
  );

  useEffect(() => {
    // Do not call the API if the token is missing.
    if (token === null) return;

    // TypeScript now knows verificationToken is a string.
    const verificationToken: string = token;

    let active = true;

    async function verify() {
      try {
        // Verify the email using the API.
        const response = await verifyEmail(verificationToken);

        // Ignore results if the component has unmounted.
        if (!active) return;

        setState("SUCCESS");
        setMessage(response.message);
      } catch (error) {
        // Ignore results if the component has unmounted.
        if (!active) return;

        setState("ERROR");
        setMessage(
          error instanceof Error
            ? error.message
            : "Unable to verify your email address.",
        );
      }
    }

    // Start email verification.
    void verify();

    // Cleanup when the component unmounts.
    return () => {
      active = false;
    };
  }, [token]);

  return (
    <main className="flex min-h-[70vh] items-center justify-center px-4 py-16">
      <section className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-lg dark:border-slate-800 dark:bg-slate-900">
        {state === "LOADING" && (
          <>
            <div className="mx-auto mb-5 h-10 w-10 animate-spin rounded-full border-4 border-blue-600 border-t-transparent" />
            <h1 className="text-2xl font-bold text-slate-900 dark:text-white">
              Verifying your email
            </h1>
          </>
        )}

        {state === "SUCCESS" && (
          <>
            <div className="mb-5 text-5xl text-green-500">✓</div>
            <h1 className="text-2xl font-bold text-slate-900 dark:text-white">
              Email verified!
            </h1>
          </>
        )}

        {state === "ERROR" && (
          <>
            <div className="mb-5 text-5xl text-red-500">!</div>
            <h1 className="text-2xl font-bold text-slate-900 dark:text-white">
              Verification failed
            </h1>
          </>
        )}

        <p className="mt-4 text-sm text-slate-600 dark:text-slate-300">
          {message}
        </p>

        {state !== "LOADING" && (
          <a
            href="/login"
            className="mt-7 inline-flex w-full justify-center rounded-xl bg-blue-600 px-5 py-3 font-semibold text-white transition hover:bg-blue-700"
          >
            Continue to sign in
          </a>
        )}
      </section>
    </main>
  );
}
