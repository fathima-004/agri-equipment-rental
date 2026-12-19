import type { ReactNode } from "react";
import { ownerLogin } from "../../../lib/domain/access";
import styles from "./owner.module.css";

export function Frame({ title, children }: { title: string; children?: ReactNode }) {
  return <main className={styles.workspace}>
    <nav><strong>Dharti360</strong><a href="/dispatch">Dispatch</a><a href="/money">Money</a><a href="/clock">Season clock</a></nav>
    <h1>{title}</h1>
    {children ?? <form action={ownerLogin}>
      <label>Owner access key <input name="key" type="password" autoComplete="current-password" required /></label>
      <button>Sign in</button>
    </form>}
  </main>;
}
