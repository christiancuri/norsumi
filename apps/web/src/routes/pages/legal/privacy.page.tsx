import { Link } from 'react-router';
import {
  ContactEmail,
  ExternalLink,
  LegalPage,
  LegalSection,
} from 'src/components/legal/legal-page';
import { config } from 'src/config';

export function PrivacyPage() {
  return (
    <LegalPage
      eyebrow="Privacy Policy"
      title={
        <>
          Your library is <em>yours</em>.
        </>
      }
      intro="norsumi turns your screenshots, links and notes into an organized library. This policy explains, in plain English, what we collect, how it is processed and how you can delete it."
    >
      <LegalSection title="Who we are">
        <p>
          norsumi is provided by <strong>Firebolt Solutions</strong>, a company
          in Brazil, which is responsible for your data (the “controller”, in
          the words of the law). For any privacy question or request, write to{' '}
          <ContactEmail />. The code is open source and available on{' '}
          <ExternalLink href={config.githubUrl}>GitHub</ExternalLink>.
        </p>
      </LegalSection>

      <LegalSection title="What we collect">
        <ul>
          <li>
            <strong>Account details:</strong> your name and email address. If
            you sign in with Google, we also receive your Google profile
            picture.
          </li>
          <li>
            <strong>Content you save:</strong> screenshots and images you
            upload, links you share, and notes you write, with the time each
            screenshot was taken and an identifier of its file on your phone.
          </li>
          <li>
            <strong>Data derived from your content:</strong> titles, summaries,
            categories, tags, text read from images, things mentioned in them
            (such as places or accounts), and search embeddings that let you
            search by meaning.
          </li>
          <li>
            <strong>Minimal technical data:</strong> your IP address, used for
            rate limiting and security.
          </li>
        </ul>
      </LegalSection>

      <LegalSection title="Photos on your Android phone">
        <p>
          The app asks for access to your photos so it can find screenshots. To
          do that, it checks the name, folder and date of the images on the
          phone. It never opens or sends the ones that aren't screenshots.
        </p>
        <ul>
          <li>
            <strong>Auto-capture</strong> is off until you agree to it on a
            screen in the app. While it is on, each new screenshot is sent to
            our server, even when the app is closed. Older screenshots are sent
            only if you ask to import them.
          </li>
          <li>
            <strong>Clean up</strong> shows the screenshots on your phone so you
            can choose which to delete. Showing them sends nothing, and nothing
            is deleted from the phone before you confirm it.
          </li>
          <li>
            <strong>Sharing to norsumi</strong> sends only what you share, and
            needs no access to your photos.
          </li>
        </ul>
        <p>
          You can turn auto-capture off in the app, or take the permission back
          in the Android settings, at any time.
        </p>
      </LegalSection>

      <LegalSection title="How your data is processed">
        <ul>
          <li>
            Your account and library data are stored in a MongoDB database.
          </li>
          <li>
            Files are encrypted with <strong>AES-256-GCM</strong>, using a key
            unique to your account, before they are stored in S3-compatible
            object storage (Backblaze B2). The storage only ever holds encrypted
            data.
          </li>
          <li>
            To title, summarize and categorize your items, their content is sent
            to AI models through <strong>OpenRouter</strong>, with{' '}
            <strong>
              Zero Data Retention enforced and data collection denied
            </strong>
            . The model providers do not keep your content or train on it.
          </li>
          <li>
            When you search, the words you type are sent the same way, to find
            items by meaning.
          </li>
          <li>
            When you save a link, our server opens the page to read its title
            and text. The app and this website may load the page's preview image
            and icon directly from that site, which then sees your IP address,
            as when you visit it.
          </li>
          <li>
            Google Sign-In only requests your basic profile: openid, email and
            profile.
          </li>
          <li>All traffic is encrypted in transit with HTTPS.</li>
        </ul>
        <p>
          To be clear: this is{' '}
          <strong>server-side encryption, not end-to-end</strong>. Our server
          must decrypt an image to show it to you and to let the AI read it. If
          you need the keys to be yours alone, you can host norsumi yourself.
        </p>
      </LegalSection>

      <LegalSection title="What we don't do">
        <ul>
          <li>No ads.</li>
          <li>No tracking or analytics cookies.</li>
          <li>We never sell your data or share it for marketing.</li>
        </ul>
      </LegalSection>

      <LegalSection title="Service providers">
        <p>
          We rely on a small number of providers to run norsumi. They process
          data only on our behalf:
        </p>
        <ul>
          <li>
            <strong>Cloudflare</strong>: network delivery and protection
          </li>
          <li>
            <strong>Our hosting company</strong>: the server that runs norsumi
          </li>
          <li>
            <strong>Backblaze</strong>: encrypted file storage
          </li>
          <li>
            <strong>MongoDB Atlas</strong>: database
          </li>
          <li>
            <strong>OpenRouter</strong>: AI routing, with Zero Data Retention
          </li>
          <li>
            <strong>Google</strong>: sign-in, if you choose it
          </li>
        </ul>
      </LegalSection>

      <LegalSection title="Retention and deletion">
        <p>
          We keep your data until you delete it. Deleting an item removes it and
          its files. In <Link to="/settings">Settings → Delete account</Link>{' '}
          you can delete your account at any time: all items, files, categories
          and sessions are removed immediately. Residual database backups expire
          within 30 days. If you no longer have the app, see{' '}
          <Link to="/delete-account">how to delete your account</Link>.
        </p>
      </LegalSection>

      <LegalSection title="Your rights">
        <p>
          You can access, correct and delete your data directly in the app. For
          anything else, including questions under data protection laws such as
          Brazil's LGPD or the GDPR, write to <ContactEmail />.
        </p>
      </LegalSection>

      <LegalSection title="Children">
        <p>norsumi is not for people under 18.</p>
      </LegalSection>

      <LegalSection title="Changes">
        <p>
          If we change this policy, we will update the date above. For
          significant changes, we will let you know in the app.
        </p>
      </LegalSection>
    </LegalPage>
  );
}
