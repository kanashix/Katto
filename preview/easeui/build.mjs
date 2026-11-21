import { build } from 'esbuild';
await build({entryPoints:['src/index.tsx'],bundle:true,minify:true,format:'iife',platform:'browser',target:'es2020',define:{'process.env.NODE_ENV':'"production"'},outfile:'../v7/easeui.js',legalComments:'inline'});
