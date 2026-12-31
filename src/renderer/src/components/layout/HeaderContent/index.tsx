import { useState } from 'react';
import { ActionIcon, Box, Flex, Button, Stack, Text, Tooltip } from '@mantine/core';
import { IS_MAC } from '@renderer/lib/platform';
import classes from './HeaderContent.module.scss';
import {
  IconDeviceDesktopCode,
  IconMessage,
  IconPlayerStopFilled,
  IconSettingsCode,
} from '@tabler/icons-react';
import { useTranslation } from 'react-i18next';
import { useCompanionStore } from '@renderer/store/useCompanionStore';
import { CompanionSettingsModal } from '@renderer/components/CompanionSettingsModal';
import { openChatWindow } from '@renderer/lib/chat-window-link';
import logoUrl from '@renderer/assets/images/logo.svg';
import logoSilhouetteUrl from '@renderer/assets/images/logo-silhouette.svg';

function HeaderContent(): React.JSX.Element {
  const { t } = useTranslation('layout');
  const [settingsOpen, setSettingsOpen] = useState(false);

  const companionActive = useCompanionStore((s) => s.active);
  const companionBusy = useCompanionStore((s) => s.busy);
  const startCompanion = useCompanionStore((s) => s.start);
  const stopCompanion = useCompanionStore((s) => s.stop);

  return (
    // Слева у macOS светофор, в Windows и Linux место под системные
    // кнопки задают переменные titlebar-area-* в CSS.
    <Flex
      align="center"
      justify="space-between"
      w="100%"
      h="100%"
      pl={IS_MAC ? 84 : undefined}
      pr={IS_MAC ? 'md' : undefined}
      className={IS_MAC ? classes.drag : `${classes.drag} ${classes.winControlsPad}`}
    >
      <Flex align="center" gap="sm" mb={-3}>
        {/* В светлой теме используем значок приложения, в тёмной — силуэт без подложки.
            Переключение CSS-ом по атрибуту схемы (lightHidden/darkHidden) — без мигания
            на старте. Декоративный: рядом имя
            приложения, поэтому alt пустой; draggable=false исключает перетаскивание картинки. */}
        <Box
          component="img"
          src={logoUrl}
          className={classes.logo}
          alt=""
          draggable={false}
          darkHidden
        />
        <Box
          component="img"
          src={logoSilhouetteUrl}
          className={classes.logo}
          alt=""
          draggable={false}
          lightHidden
        />
        <Stack gap={0}>
          <Text fw={700} size="sm" lh={1.15}>
            {t('appName')}
          </Text>
          {/* 12px (меньше xs): подзаголовок компактнее — системные кнопки теперь
              делят ширину хэдера, на узком окне всё должно вмещаться. */}
          <Text fz={12} c="dimmed" lh={1.15}>
            {t('appTagline')}
          </Text>
        </Stack>
      </Flex>
      <Flex gap="sm" align="center" className={classes.noDrag}>
        {/* Отдельное окно текстового чата — зеркало ChatPage. */}
        <Tooltip label={t('chatWindow.open')}>
          <ActionIcon
            size={30}
            variant="default"
            color="gray"
            onClick={openChatWindow}
            aria-label={t('chatWindow.open')}
          >
            <IconMessage size={18} />
          </ActionIcon>
        </Tooltip>
        <Button
          size="xs"
          variant="default"
          color="gray"
          leftSection={<IconSettingsCode size={18} />}
          onClick={() => setSettingsOpen(true)}
        >
          {t('companion.settingsButton')}
        </Button>
        <CompanionSettingsModal opened={settingsOpen} onClose={() => setSettingsOpen(false)} />

        {companionActive ? (
          <Button
            size="xs"
            variant="outline"
            color="red"
            loading={companionBusy}
            leftSection={<IconPlayerStopFilled size={18} />}
            onClick={() => void stopCompanion()}
          >
            {t('companion.stop')}
          </Button>
        ) : (
          <Button
            size="xs"
            variant="outline"
            loading={companionBusy}
            leftSection={<IconDeviceDesktopCode size={18} />}
            onClick={() => void startCompanion()}
          >
            {t('companion.run')}
          </Button>
        )}
      </Flex>
    </Flex>
  );
}

export default HeaderContent;
