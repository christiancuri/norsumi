import { Link } from 'react-router';
import {
  ContactEmail,
  LegalPage,
  LegalSection,
} from 'src/components/legal/legal-page';

/** Google Play links here: it must work signed out and without the app. */
export function DeleteAccountPage() {
  return (
    <LegalPage
      eyebrow="Delete your account"
      title={
        <>
          Leaving <em>norsumi</em>.
        </>
      }
      intro="You can delete your norsumi account and everything in it at any time, with or without the Android app."
    >
      <LegalSection title="On this website">
        <ul>
          <li>
            <Link to="/login">Sign in</Link> with the account you want to
            delete.
          </li>
          <li>
            Open <Link to="/settings">Settings</Link> and choose{' '}
            <strong>Delete account</strong>.
          </li>
          <li>
            Confirm with your password, if your account has one. The deletion
            starts right away.
          </li>
        </ul>
      </LegalSection>

      <LegalSection title="In the Android app">
        <p>
          Open <strong>Settings</strong>, scroll to the end and tap{' '}
          <strong>Delete account</strong>.
        </p>
      </LegalSection>

      <LegalSection title="If you can't sign in">
        <p>
          Write to <ContactEmail /> from the email address of your account and
          ask us to delete it. We answer within 15 days, at no cost.
        </p>
      </LegalSection>

      <LegalSection title="What is deleted">
        <p>
          Your name, email address and sign-in details, and every screenshot,
          link, note, category and file in your library. This can't be undone.
          Residual database backups expire within 30 days. Screenshots stored on
          your phone stay there.
        </p>
      </LegalSection>

      <LegalSection title="To delete only some items">
        <p>
          You don't need to delete your account: delete any item from your
          library, in the app or on this website, and its files go with it.
        </p>
      </LegalSection>
    </LegalPage>
  );
}
