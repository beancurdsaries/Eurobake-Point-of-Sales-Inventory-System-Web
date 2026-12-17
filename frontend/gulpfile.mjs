// Gulp handles the build chores the Angular CLI does not: stamping the build and compiling the
// static maintenance page that nginx serves while the API services restart (502/503/504).
import { execSync } from 'node:child_process';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import gulp from 'gulp';
import gulpSass from 'gulp-sass';
import * as dartSass from 'sass';

const { src, dest, parallel, watch } = gulp;
const sass = gulpSass(dartSass);

function git(command) {
  try {
    return execSync(`git ${command}`, { stdio: ['ignore', 'pipe', 'ignore'] })
      .toString()
      .trim();
  } catch {
    return 'unknown';
  }
}

/** public/build-info.json: shown on the Settings page and handy when matching a bug to a build. */
export function buildInfo(done) {
  const pkg = JSON.parse(readFileSync('package.json', 'utf8'));
  const info = {
    version: process.env.APP_VERSION || pkg.version,
    commit: process.env.GIT_COMMIT || git('rev-parse --short HEAD'),
    builtAt: new Date().toISOString(),
  };
  mkdirSync('public', { recursive: true });
  writeFileSync('public/build-info.json', JSON.stringify(info, null, 2) + '\n');
  done();
}

export function maintenanceStyles() {
  return src('maintenance/*.scss')
    .pipe(sass({ style: 'compressed', loadPaths: ['src/styles'] }).on('error', sass.logError))
    .pipe(dest('dist/maintenance'));
}

export function maintenancePage() {
  return src('maintenance/*.{html,json}').pipe(dest('dist/maintenance'));
}

export const maintenance = parallel(maintenanceStyles, maintenancePage);

export function watchMaintenance() {
  watch(['maintenance/**', 'src/styles/**'], maintenance);
}

export default parallel(buildInfo, maintenance);
