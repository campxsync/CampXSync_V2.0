# IADM-02-US-047 headed demo

**Pass:** 8/8 (includes US-042 renew).  
**Video:** `page@8980968d0c23faf0a47a5c42460440ac.webm`  
**Renew shot:** `05a_r01_renew.png`

```json
{
  "story": "IADM-02-US-047",
  "results": [
    {
      "step": "R01 open delegations desk",
      "ok": true,
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\01_r01_desk.png"
    },
    {
      "step": "R01 list shows seeded website grant",
      "ok": true,
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\02_r01_grant.png"
    },
    {
      "step": "Refuse locked setting grant",
      "ok": true,
      "refuse": {
        "status": 403,
        "detail": "This setting is locked by IADM policy and can never be delegated."
      },
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\03_refuse_locked.png"
    },
    {
      "step": "Refuse off-catalogue grant",
      "ok": true,
      "offCat": {
        "status": 400,
        "detail": "This item is not on the delegable catalogue and cannot be granted."
      },
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\04_refuse_off_catalogue.png"
    },
    {
      "step": "US-042 R01 renew creates new 90-day grant",
      "ok": true,
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\05a_r01_renew.png"
    },
    {
      "step": "R01 revoke",
      "ok": true,
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\05_r01_revoke.png"
    },
    {
      "step": "R03 open desk",
      "ok": true,
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\06_r03_desk.png"
    },
    {
      "step": "R04 College Admin no delegation controls",
      "ok": true,
      "url": "http://127.0.0.1:3000/platform/configuration/delegations",
      "errText": "you are not authorized for this action.",
      "shot": "D:\\CampXSync\\CampXSync_V2.0\\docs\\iadm\\iadm-02\\evidence\\delegation\\07_r04_denied.png"
    }
  ],
  "pass": 8,
  "total": 8
}
```
