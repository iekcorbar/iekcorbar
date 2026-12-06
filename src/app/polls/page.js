import PollsClient from './PollsClient';

export const metadata = {
  title: 'Community Polls — Iekcorbar',
  description: 'Vote on community decisions. Logged-in members vote with their account, guests with their IP address.'
};

export default function PollsPage() {
  return <PollsClient />;
}
