import { GraphicEntityModule } from './entity-module/GraphicEntityModule.js';
import { TooltipModule } from './tooltip-module/TooltipModule.js';
import { ToggleModule } from './toggle-module/ToggleModule.js';
import { EndScreenModule } from './endscreen-module/EndScreenModule.js';

export const gameName = 'Painted';

// Player colours (player list, end screen): team A blues for players 0 and 2, team B oranges for 1 and 3.
// Same as Palette.PLAYER in the Java viewer.
export const playerColors = [
  '#2C6BFF',
  '#FF6A1A',
  '#42B8FF',
  '#FFAE24'
];

// List of viewer modules used by the game
export const modules = [
  GraphicEntityModule,
  TooltipModule,
  ToggleModule,
  EndScreenModule
];

// Toggles displayed in the viewer options
export const options = [
  ToggleModule.defineToggle({
    toggle: 'debug',
    title: 'DEBUG (COORDINATES & ROBOT IDS)',
    values: {
      'ON': true,
      'OFF': false
    },
    default: false
  }),
  ToggleModule.defineToggle({
    toggle: 'messages',
    title: 'ROBOT MESSAGES',
    values: {
      'SHOW': true,
      'HIDE': false
    },
    default: true
  })
];
