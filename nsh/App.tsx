import { mount } from "nsh";
import { Window } from "nsh/desktop";
import { loadPreferences } from "./src/services/preferences";
import { AppShell } from "./src/shell/AppShell";

function App() {
  return (
    <Window id="main">
      <AppShell />
    </Window>
  );
}

loadPreferences();
mount(App);
