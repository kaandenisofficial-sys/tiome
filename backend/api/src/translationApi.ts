import express from 'express';
import {createHash} from 'crypto';

export type Translation = {messageId:string;sourceHash:string;sourceLanguage:string;targetLanguage:string;translatedText:string;sameLanguage:boolean};
export class TranslationError extends Error {
  constructor(public status:number,public code:string,public retryAfter=0){super(code);}
}
export interface TranslationServices {
  authenticate(token:string):Promise<string>;
  profile(uid:string):Promise<any>;
  message(id:string):Promise<any>;
  reserve(uid:string,tokens:number):Promise<void>;
  translate(text:string,target:string):Promise<{sourceLanguage:string;translatedText:string}>;
}
const idPattern=/^[a-zA-Z0-9_-]{1,180}$/;
export function languageBase(tag:string):string {
  const base=tag.toLowerCase().split('-')[0];return base==='iw'?'he':base;
}
export function translationTarget(value:any):string {
  const tag=String(value||'').trim();
  if(!/^[a-z]{2,3}(?:-[A-Za-z0-9]{2,8}){0,2}$/.test(tag)||tag==='und')throw new TranslationError(400,'invalid_language');
  return tag;
}
function timestamp(value:any):number {
  if(typeof value?.toMillis==='function')return value.toMillis();
  if(value?.seconds||value?._seconds)return Number(value.seconds||value._seconds)*1000;
  return typeof value==='number'?value:Date.parse(value||'')||0;
}
export function activeTranslationPremium(profile:any,now=Date.now()):boolean {
  const expires=timestamp(profile?.premiumExpiresAt);
  return !!profile?.isPremium&&(!expires||expires>now);
}
export function translationText(record:any,uid:string):string {
  if(!record||String(record.receiverId||record.to)!==uid||String(record.senderId||record.from)===uid)
    throw new TranslationError(403,'not_allowed');
  if(record.deleted||record.recalled||(record.deletedFor||[]).includes(uid))throw new TranslationError(410,'content_deleted');
  if((record.type||'text')!=='text'||record.systemEvent||record.callId||record.sharedContentId)throw new TranslationError(400,'text_only');
  const text=String(record.text||'');
  if(!text.trim()||text.length>2000)throw new TranslationError(400,'text_length');
  return text;
}

export function createTranslationApp(services:TranslationServices){
  const app=express();
  const pending=new Map<string,Promise<Translation>>();
  app.disable('x-powered-by');
  app.use((req,res,next)=>{
    res.setHeader('Cache-Control','private,no-store');
    res.setHeader('Access-Control-Allow-Origin','*');
    res.setHeader('Access-Control-Allow-Headers','Authorization,Content-Type');
    res.setHeader('Access-Control-Allow-Methods','POST,OPTIONS');
    if(req.method==='OPTIONS'){res.sendStatus(204);return;}next();
  });
  app.use(async(req,res,next)=>{
    try{
      const token=String(req.header('Authorization')||'').match(/^Bearer\s+(.+)$/i)?.[1];
      if(!token)throw new TranslationError(401,'sign_in');
      const uid=await services.authenticate(token).catch(()=>{throw new TranslationError(401,'sign_in');});
      if(!idPattern.test(uid))throw new TranslationError(401,'sign_in');
      res.locals.uid=uid;next();
    }catch(e){next(e);}
  });
  app.use(express.json({limit:'2kb'}));
  app.post('/api/translation',async(req,res,next)=>{
    try{
      const uid=res.locals.uid,target=translationTarget(req.body?.targetLanguage),id=String(req.body?.messageId||'');
      if(!idPattern.test(id))throw new TranslationError(400,'invalid_message');
      // The client cannot supply another person's arbitrary text or claim Premium.
      if(!activeTranslationPremium(await services.profile(uid)))throw new TranslationError(403,'premium_required');
      const text=translationText(await services.message(id),uid);
      const sourceHash=createHash('sha256').update(text,'utf8').digest('hex'),key=`${uid}|${id}|${sourceHash}|${target}`;
      let work=pending.get(key);
      if(!work){
        work=(async()=>{
          // Conservative reservation includes the prompt and the maximum output, even on failures.
          await services.reserve(uid,500+Buffer.byteLength(text,'utf8')*2);
          const output=await services.translate(text,target),source=languageBase(output.sourceLanguage);
          if(!/^[a-z]{2,3}$/.test(source)||!output.translatedText?.trim()||output.translatedText.length>6000)
            throw new TranslationError(502,'invalid_translation');
          const sameLanguage=source===languageBase(target);
          const value={messageId:id,sourceHash,sourceLanguage:source,targetLanguage:target,translatedText:sameLanguage?text:output.translatedText,sameLanguage};
          return value;
        })();
        pending.set(key,work);work.finally(()=>pending.delete(key)).catch(()=>{});
      }
      res.json(await work);
    }catch(e){next(e);}
  });
  app.use((error:any,_req:express.Request,res:express.Response,_next:express.NextFunction)=>{
    const status=error instanceof TranslationError?error.status:error?.type==='entity.parse.failed'?400:error?.type==='entity.too.large'?413:503;
    if(error instanceof TranslationError&&error.retryAfter)res.setHeader('Retry-After',String(error.retryAfter));
    // Never return provider payloads, private message contents or API keys in errors/logs.
    res.status(status).json({error:error instanceof TranslationError?error.code:'translation_unavailable',retryAfter:error.retryAfter||0});
  });
  return app;
}
