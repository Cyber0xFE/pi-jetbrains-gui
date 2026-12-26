import { useCallback, useMemo, useState, type JSX } from "react";
import { formatWhen } from "../format";
import { useI18n } from "../i18n";
import type { SessionSummary, TreeEntry } from "../types";
import { Picker, type PickerItem } from "./Picker";

interface Props {
  sessions: SessionSummary[];
  tree: TreeEntry[];
  leafId: string | null;
  loading: boolean;
  initialTab?: Tab;
  onClose: () => void;
  onNewSession: () => void;
  onRename: (name: string, path?: string) => void;
  onRefresh: () => void;
  onSwitch: (path: string, sessionId?: string) => void;
  onDelete: (path: string) => void;
  onFork: (entryId: string, images: TreeEntry["images"]) => void;
}

type Tab = "sessions" | "fork";

/**
 * One dialog for the session list and forking (plan M3.2 / M3.3). Sessions select via
 * `switch_session`; the fork tab lists only user messages, and clicking a row or its fork button
 * calls `fork` with its entry id.
 */
export function SessionDialog({
  sessions,
  tree,
  leafId,
  loading,
  initialTab = "sessions",
  onClose,
  onNewSession,
  onRename,
  onRefresh,
  onSwitch,
  onDelete,
  onFork,
}: Props): JSX.Element {
  const { t } = useI18n();
  const [tab, setTab] = useState<Tab>(initialTab);
  const [renameOpen, setRenameOpen] = useState(false);
  const [renameValue, setRenameValue] = useState("");
  const [renameTarget, setRenameTarget] = useState<SessionSummary | null>(null);

  const openRename = useCallback((session: SessionSummary): void => {
    setRenameTarget(session);
    setRenameValue(session.name?.trim() ?? "");
    setRenameOpen(true);
  }, []);

  const sessionItems = useMemo<PickerItem[]>(
    () =>
      sessions.map((session) => ({
        key: session.path,
        label: session.name?.trim() || session.firstMessage?.trim() || session.id,
        detail: `${session.messageCount} ${t("messages")} · ${formatWhen(session.modified)}`,

        badge: session.current ? t("current") : undefined,
        active: session.current,
        onRename: () => openRename(session),
        onDelete: () => onDelete(session.path),
      })),
    [sessions, onDelete, openRename],
  );

  const treeItems = useMemo<PickerItem[]>(
    () =>
      tree
        .filter(isUserRow)
        .map((entry) => treeItem(entry, leafId, onFork, t)),
    [tree, leafId, onFork, t],
  );

  const items = tab === "sessions" ? sessionItems : treeItems;
  const submitRename = (): void => {
    const name = renameValue.trim();
    if (!name || !renameTarget) return;
    onRename(name, renameTarget.current ? undefined : renameTarget.path);
    setRenameOpen(false);
    setRenameTarget(null);
  };

  return (
    <>
    <Picker
      title={tab === "sessions" ? t("sessions") : t("forkSession")}
      items={items}
      scrollPosition={tab === "fork" ? "bottom" : "top"}
      placeholder={tab === "sessions" ? t("filterSessions") : t("filterForkMessages")}
      emptyText={
        loading
          ? t("loadingSessions")
          : tab === "sessions"
            ? t("noSessions")
            : t("noForkMessages")
      }
      actions={
        <>
          <button
            type="button"
            className={`button button-secondary button-icon ${tab === "sessions" ? "button-tab-active" : ""}`}
            onClick={() => setTab("sessions")}
            aria-label={t("sessions")}
            title={t("sessions")}
          >
            <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
              <path d="M8 6h13M8 12h13M8 18h13M3.5 6h.01M3.5 12h.01M3.5 18h.01" />
            </svg>
          </button>
          <button
            type="button"
            className={`button button-secondary button-icon ${tab === "fork" ? "button-tab-active" : ""}`}
            onClick={() => setTab("fork")}
            aria-label={t("forkSession")}
            title={t("forkSession")}
          >
            <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
              <path d="M6 3v12" />
              <circle cx="6" cy="18" r="3" />
              <circle cx="18" cy="6" r="3" />
              <path d="M18 9a9 9 0 0 1-9 9" />
            </svg>
          </button>
          <button
            type="button"
            className="button button-secondary button-icon"
            onClick={onRefresh}
            aria-label={t("refresh")}
            title={t("refresh")}
          >
            <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
              <path d="M20 12a8 8 0 1 1-2.34-5.66M20 4v4h-4" />
            </svg>
          </button>
          <button
            type="button"
            className="button button-icon"
            onClick={onNewSession}
            aria-label={t("newSession")}
            title={t("newSession")}
          >
            <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
              <path d="M12 5v14M5 12h14" />
            </svg>
          </button>
        </>
      }
      onSelect={(item) => {
        if (tab === "sessions") {
          const session = sessions.find((candidate) => candidate.path === item.key);
          onSwitch(item.key, session?.id);
        } else {
          const entry = tree.find((candidate) => candidate.id === item.key);
          if (entry?.forkable) onFork(entry.id, entry.images);
        }
      }}
      onClose={onClose}
    />
    {renameOpen && (
      <div className="overlay overlay-front" role="presentation">
        <form
          className="rename-dialog"
          role="dialog"
          aria-label={t("renameSession")}
          onSubmit={(event) => {
            event.preventDefault();
            submitRename();
          }}
        >
          <h2 className="picker-title">{t("renameSession")}</h2>
          <input
            autoFocus
            className="picker-search rename-input"
            value={renameValue}
            maxLength={120}
            placeholder={t("sessionTitle")}
            onChange={(event) => setRenameValue(event.target.value)}
          />
          <div className="rename-hint">{t("renameHint")}</div>
          <footer className="picker-footer">
            <button
              type="button"
              className="button button-secondary"
              onClick={() => {
                setRenameOpen(false);
                setRenameTarget(null);
              }}
            >
              {t("cancel")}
            </button>
            <button type="submit" className="button" disabled={!renameValue.trim() || !renameTarget}>
              {t("save")}
            </button>
          </footer>
        </form>
      </div>
    )}
    </>
  );
}

function isUserRow(entry: TreeEntry): boolean {
  return entry.type === "message" && entry.role === "user";
}

/** Fork rows keep their branch depth and expose a "fork from here" action. */
function treeItem(
  entry: TreeEntry,
  leafId: string | null,
  onFork: (entryId: string, images: TreeEntry["images"]) => void,
  t: ReturnType<typeof useI18n>["t"],
): PickerItem {
  return {
    key: entry.id,
    label: entry.label?.trim() || entry.text || `[${entry.type}]`,
    badge: entry.active ? t("active") : undefined,
    active: entry.active || entry.id === leafId,
    disabled: !entry.forkable,
    depth: entry.depth,
    onAction: entry.forkable ? () => onFork(entry.id, entry.images) : undefined,
    actionLabel: entry.forkable ? t("forkFromHere") : undefined,
  };
}
