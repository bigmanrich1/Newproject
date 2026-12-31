import { useEffect } from 'react';
import { ActionIcon, AppShell, Stack, NavLink, Paper, Progress, Text, Button } from '@mantine/core';
import {
  IconHistory,
  IconSmartHome,
  IconCodeAi,
  IconBadge3d,
  IconTextScanAi,
  IconTool,
  IconAdjustmentsAlt,
  IconCalendarClock,
  IconNetwork,
  IconX,
} from '@tabler/icons-react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useUpdatesStore } from '@renderer/store/useUpdatesStore';
import { useMigrationStore } from '@renderer/store/useMigrationStore';
import { ProfileSwitcher } from '@renderer/components/layout/ProfileSwitcher';

// Подписи пунктов — ключи i18n-неймспейса `layout` (nav.*); резолв в
// рендере, чтобы навигация перерисовывалась живьём при смене языка. `as const` —
// labelKey становится юнионом литералов и проходит типизацию ключей t().
const navItems = [
  { labelKey: 'nav.home', path: '/main', icon: IconSmartHome },
  { labelKey: 'nav.modules', path: '/modules', icon: IconCodeAi },
  { labelKey: 'nav.avatars', path: '/avatars', icon: IconBadge3d },
  { labelKey: 'nav.character', path: '/character', icon: IconTextScanAi },
  { labelKey: 'nav.scheduler', path: '/scheduler', icon: IconCalendarClock },
  { labelKey: 'nav.connectors', path: '/connectors', icon: IconNetwork },
  { labelKey: 'nav.skills', path: '/skills', icon: IconTool },
  { labelKey: 'nav.settings', path: '/settings', icon: IconAdjustmentsAlt },
  { labelKey: 'nav.history', path: '/history', icon: IconHistory },
] as const;

// Плашка «Update ready»: ОВЕРЛЕЙ поверх пунктов навбара,
// прижат к его низу absolute-позиционированием (навбар AppShell — fixed-элемент,
// он и есть containing block) — при малой высоте окна плашку не выталкивает за
// край, она перекрывает нижние пункты (хэдер перегружен,
// туда не добавляем). Появляется только после загрузки обновления. Крестик
// скрывает плашку до конца сессии, команда обновления остаётся в меню.
function UpdateReadyPanel(): React.JSX.Element | null {
  const { t } = useTranslation('layout');
  const { t: tCommon } = useTranslation('common');
  const status = useUpdatesStore((s) => s.status);
  const dismissed = useUpdatesStore((s) => s.dismissed);
  const installNow = useUpdatesStore((s) => s.installNow);
  const dismiss = useUpdatesStore((s) => s.dismiss);
  const init = useUpdatesStore((s) => s.init);
  useEffect(() => init(), [init]);

  // Миграционный мостик смены подписи: в миграционном релизе плашка
  // занимает тот же слот — Download → прогресс → «Install». Одновременно с
  // обычным обновлением не сосуществует (старый фид заморожен), но при конфликте
  // мостик приоритетнее.
  const migration = useMigrationStore();
  const initMigration = useMigrationStore((s) => s.init);
  useEffect(() => initMigration(), [initMigration]);

  const migrationVisible = migration.armed && !migration.dismissed;
  const installing = !migrationVisible && status === 'installing';
  // При запуске из меню показываем ожидание и после закрытия плашки.
  const updateVisible = installing || (status === 'downloaded' && !dismissed);

  if (!migrationVisible && !updateVisible) return null;
  const onDismiss = migrationVisible ? migration.dismiss : dismiss;
  return (
    <div style={{ position: 'absolute', bottom: 8, left: 8, right: 8 }}>
      <Paper
        p="sm"
        radius="md"
        shadow="md"
        // «Грамматика» темы: разделение заливкой, не рамкой.
        // position: relative — якорь для углового крестика.
        style={{
          position: 'relative',
          background: 'light-dark(var(--mantine-color-gray-1), var(--app-surface-card))',
        }}
      >
        {/* Крестик — абсолютом в углу, ВНЕ флекс-ряда заголовка: в ряду он отъедал
            ~40px и русский заголовок переносился на две строки. */}
        {!installing && (
          <ActionIcon
            variant="subtle"
            color="gray"
            size="xs"
            onClick={onDismiss}
            aria-label={tCommon('dismiss')}
            style={{ position: 'absolute', top: 6, right: 6 }}
          >
            <IconX size={12} />
          </ActionIcon>
        )}
        {/* pr: резерв под угловой крестик, чтобы длинный заголовок не залезал под
            него. Иконки слева нет — в узком сайдбаре она провоцировала перенос
            заголовка на две строки. */}
        <Text size="sm" fw={600} pr={20} role="status">
          {t('updates.title')}
        </Text>
        {migrationVisible ? (
          migration.phase === 'downloading' ? (
            <Progress value={migration.progress} size="lg" mt="sm" striped animated />
          ) : migration.phase === 'ready' ? (
            <Button fullWidth size="xs" mt="sm" onClick={migration.install}>
              {t('updates.quitInstall')}
            </Button>
          ) : (
            <Button fullWidth size="xs" mt="sm" onClick={migration.download}>
              {t('updates.download')}
            </Button>
          )
        ) : (
          <Button
            fullWidth
            size="xs"
            mt="sm"
            loading={installing}
            aria-busy={installing}
            onClick={installNow}
          >
            {t('updates.restartNow')}
          </Button>
        )}
      </Paper>
    </div>
  );
}

function NavbarContent(): React.JSX.Element {
  const navigate = useNavigate();
  const location = useLocation();
  const { t } = useTranslation('layout');

  return (
    <>
      {/* Пункты прокручиваются, если окно ниже их суммы с переключателем профилей —
          у минимальной высоты окна (540) запас по высоте почти нулевой. Нативная
          прокрутка, не ScrollArea: её внутренняя таблица раздвигается под nowrap-подписи. */}
      <AppShell.Section grow p="xs" mih={0} style={{ overflowY: 'auto' }}>
        <Stack gap={4}>
          {navItems.map((item) => {
            const Icon = item.icon;
            const active = location.pathname.startsWith(item.path);

            return (
              <NavLink
                pt={10}
                pb={10}
                key={item.path}
                label={t(item.labelKey)}
                leftSection={<Icon size={18} stroke={2} />}
                active={active}
                onClick={() => navigate(item.path)}
              />
            );
          })}
        </Stack>
      </AppShell.Section>
      {/* Переключатель профилей-персонажей — внизу сайдбара, как аккаунт в
          больших приложениях; плашка обновления ниже по коду ложится поверх него. */}
      <AppShell.Section p="xs">
        <ProfileSwitcher />
      </AppShell.Section>
      <UpdateReadyPanel />
    </>
  );
}

export default NavbarContent;
