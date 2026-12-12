import { Client, GatewayIntentBits, Events } from 'discord.js';
import { config, validateConfig } from './config.js';
import { ensureModel, generateText } from './opencode.js';
import { retrieve, knowledgeStats } from './knowledge.js';
import { buildPrompt, guardOutput, splitDiscordMessage } from './prompt.js';
import { isToolCall, executeTool } from './tools.js';

validateConfig();

const client = new Client({
  intents: [GatewayIntentBits.Guilds, GatewayIntentBits.GuildMessages, GatewayIntentBits.MessageContent],
});

const histories = new Map();
const lastReplyAt = new Map();
const queues = new Map();

function enqueue(channelId, job) {
  const previous = queues.get(channelId) || Promise.resolve();
  const next = previous.then(job, job);
  queues.set(channelId, next.catch(() => {}));
  return next;
}

async function scopeFor(message) {
  if (config.publicChannelId && message.channel.id === config.publicChannelId) return 'public';
  if (config.staffChannelId && message.channel.id === config.staffChannelId) {
    // The Discord role check is the hard boundary; channel permissions are the
    // second one. Never fall back to public answers in the staff channel.
    // Strict allowlist: the configured user IDs are the only staff, period.
    const isOwner = config.staffUserIds.includes(message.author.id);
    const cached = message.member?.roles?.cache;
    let allowed = !!cached && config.staffRoleIds.some((id) => cached.has(id));
    if (!allowed && message.guild) {
      // Cached roles can be incomplete without the GuildMembers intent; ask
      // Discord once directly before denying an otherwise valid staff member.
      try {
        const fresh = await message.guild.members.fetch(message.author.id);
        allowed = fresh.roles.cache.some((role) => config.staffRoleIds.includes(role.id));
      } catch { /* keep the cached result */ }
    }
    if (!isOwner && !allowed) {
      console.log(
        `[discord-bot] staff access denied: ${message.author.tag} (${message.author.id}) ` +
        `roles=${[...(cached?.keys() || [])].join(',') || '(none cached)'}`
      );
      return null;
    }
    return 'staff';
  }
  return null;
}

function remember(channelId, role, text) {
  const history = histories.get(channelId) || [];
  history.push({ role, text: String(text).slice(0, 900) });
  while (history.length > config.historyLimit) history.shift();
  histories.set(channelId, history);
}

client.on(Events.MessageCreate, async (message) => {
  if (message.author.bot) return;
  const scope = await scopeFor(message);
  if (!scope) return;

  const question = String(message.content || '').trim();
  if (!question) return;
  if (question.length > 1500) {
    await message.reply('Could you keep your question a bit shorter? Thanks!');
    return;
  }

  const now = Date.now();
  if (now - (lastReplyAt.get(message.channel.id) || 0) < config.cooldownMs) return;
  lastReplyAt.set(message.channel.id, now);

  await message.channel.sendTyping().catch(() => {});

  try {
    await enqueue(message.channel.id, async () => {
      const references = retrieve(question, scope);
      const prompt = buildPrompt({
        scope,
        question,
        history: histories.get(message.channel.id) || [],
        references,
      });
      let raw = await generateText(prompt);
      if (scope === 'staff') {
        const call = isToolCall(raw);
        if (call) {
          console.log(`[discord-bot] staff tool call: ${call.tool}`);
          const result = await executeTool(call.tool, call.args);
          const followup = buildPrompt({
            scope,
            question,
            history: histories.get(message.channel.id) || [],
            references: `${references}\n\nTOOL RESULT (${call.tool}):\n${result}`,
            toolUsed: true,
          });
          raw = await generateText(followup);
        }
      }
      const answer = guardOutput(raw || '', scope);
      const parts = splitDiscordMessage(
        answer || "Sorry, I couldn't think of an answer. Please ask a staff member or check https://iekcorbar.com/wiki."
      );
      remember(message.channel.id, 'user', question);
      remember(message.channel.id, 'assistant', parts.join('\n'));
      await message.reply(parts[0]);
      for (const part of parts.slice(1)) await message.channel.send(part);
    });
  } catch (error) {
    console.error('[discord-bot] request failed:', error?.message || error);
    await message.reply("Sorry, I couldn't answer right now. Please try again in a moment, or ask a staff member.").catch(() => {});
  }
});

client.once(Events.ClientReady, (ready) => {
  console.log(`[discord-bot] ready as ${ready.user.tag}`);
  console.log(`[discord-bot] public channel ${config.publicChannelId}, staff channel ${config.staffChannelId || '(disabled)'}`);
  console.log(`[discord-bot] model ${config.opencode.provider}/${config.opencode.model} via ${config.opencode.url}`);
});

async function main() {
  const stats = knowledgeStats();
  console.log(`[discord-bot] knowledge: ${stats.public} public chunks, ${stats.staff} staff chunks`);
  await ensureModel();
  console.log('[discord-bot] OpenCode model verified (stateless generation, no tools)');
  await client.login(config.discordToken);
}

for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => {
    console.log(`[discord-bot] ${signal} — shutting down`);
    client.destroy();
    process.exit(0);
  });
}

main().catch((error) => {
  console.error('[discord-bot] startup failed:', error?.message || error);
  process.exit(1);
});
